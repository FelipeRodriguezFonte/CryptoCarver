package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.BatchItem;
import com.cryptocarver.crypto.icsf.Finding;
import com.cryptocarver.crypto.icsf.IcsfBatchReport;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.InventoryRow;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Builds, writes and reads {@link IcsfInventorySnapshot}s. */
public final class IcsfInventorySnapshots {

    private IcsfInventorySnapshots() { }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** The result of reading a snapshot: the snapshot, and what was dropped or doubtful. */
    public record ParsedSnapshot(IcsfInventorySnapshot snapshot, List<IcsfText> warnings) {
        public ParsedSnapshot {
            warnings = List.copyOf(warnings);
        }
    }

    // ---------------------------------------------------------------------
    // From a report
    // ---------------------------------------------------------------------
    public static IcsfInventorySnapshot fromReport(IcsfBatchReport report) {
        List<IcsfInventorySnapshot.Entry> entries = new ArrayList<>(report.total());
        for (BatchItem item : report.items()) {
            InventoryRow row = item.row();
            Map<String, String> fields = new TreeMap<>();
            for (InventoryColumn column : IcsfInventorySnapshot.COLUMNS) {
                fields.put(column.name(), row.get(column));
            }
            // Stored as a sorted list of codes so that comparison is by set, not by the
            // order the detector happened to raise them in.
            List<String> codes = new ArrayList<>();
            for (Finding finding : item.findings()) codes.add(finding.code().code());
            fields.put(InventoryColumn.FINDINGS.name(), IcsfInventorySnapshot.joinFindings(codes));
            entries.add(new IcsfInventorySnapshot.Entry(item.entry().label(), item.entry().index(),
                    row.failed() ? IcsfInventorySnapshot.STATUS_ERROR : IcsfInventorySnapshot.STATUS_OK,
                    fields));
        }
        return new IcsfInventorySnapshot(IcsfInventorySnapshot.SCHEMA, IcsfInventorySnapshot.VERSION,
                report.generated(), report.origin().value(), entries);
    }

    // ---------------------------------------------------------------------
    // JSON
    // ---------------------------------------------------------------------
    /** Stable output: keys in alphabetical order, pretty printed, entries in their original order. */
    public static String toJson(IcsfInventorySnapshot snapshot) {
        JsonObject root = new JsonObject();
        JsonArray entries = new JsonArray();
        for (IcsfInventorySnapshot.Entry entry : snapshot.entries()) {
            JsonObject object = new JsonObject();
            JsonObject fields = new JsonObject();
            for (Map.Entry<String, String> field : entry.fields().entrySet()) { // already sorted
                fields.addProperty(field.getKey(), field.getValue());
            }
            object.add("fields", fields);
            object.addProperty("id", entry.id());
            object.addProperty("index", entry.index());
            object.addProperty("status", entry.status());
            entries.add(object);
        }
        root.add("entries", entries);
        root.addProperty("generated", snapshot.generated());
        root.addProperty("origin", snapshot.origin());
        root.addProperty("schema", snapshot.schema());
        root.addProperty("schemaVersion", snapshot.schemaVersion());
        return GSON.toJson(root) + "\n";
    }

    /**
     * Reads a snapshot.
     *
     * @throws SnapshotFormatException when the text is not JSON, or its schema or version is not
     *         the one this build understands: a different version is never reconciled silently
     */
    public static ParsedSnapshot parse(String json) {
        JsonObject root;
        try {
            JsonElement element = JsonParser.parseString(json == null ? "" : json);
            if (!element.isJsonObject()) {
                throw new SnapshotFormatException(IcsfText.of("icsf.diff.error.notSnapshot"));
            }
            root = element.getAsJsonObject();
        } catch (JsonParseException exception) {
            throw new SnapshotFormatException(IcsfText.of("icsf.diff.error.notJson"));
        }

        String schema = string(root, "schema");
        if (!IcsfInventorySnapshot.SCHEMA.equals(schema)) {
            throw new SnapshotFormatException(IcsfText.of("icsf.diff.error.schema",
                    schema == null ? "?" : schema, IcsfInventorySnapshot.SCHEMA));
        }
        int version = -1;
        JsonElement versionElement = root.get("schemaVersion");
        if (versionElement != null && versionElement.isJsonPrimitive()
                && versionElement.getAsJsonPrimitive().isNumber()) {
            double value = versionElement.getAsDouble();
            version = value == Math.rint(value) ? (int) value : -1;
        }
        if (version != IcsfInventorySnapshot.VERSION) {
            throw new SnapshotFormatException(IcsfText.of("icsf.diff.error.version",
                    versionElement == null ? "?" : versionElement.toString().replace("\"", ""),
                    String.valueOf(IcsfInventorySnapshot.VERSION)));
        }
        JsonElement entriesElement = root.get("entries");
        if (entriesElement == null || !entriesElement.isJsonArray()) {
            throw new SnapshotFormatException(IcsfText.of("icsf.diff.error.noEntries"));
        }

        List<IcsfText> warnings = new ArrayList<>();
        Set<String> unknownColumns = new LinkedHashSet<>();
        List<IcsfInventorySnapshot.Entry> entries = new ArrayList<>();
        int position = 0;
        for (JsonElement element : entriesElement.getAsJsonArray()) {
            position++;
            entries.add(readEntry(element, position, warnings, unknownColumns));
        }
        for (String column : unknownColumns) {
            warnings.add(IcsfText.of("icsf.diff.warn.unknownField", column));
        }
        IcsfInventorySnapshot snapshot = new IcsfInventorySnapshot(schema, version,
                string(root, "generated"), string(root, "origin"), entries);
        return new ParsedSnapshot(snapshot, warnings);
    }

    private static IcsfInventorySnapshot.Entry readEntry(JsonElement element, int position,
                                                         List<IcsfText> warnings,
                                                         Set<String> unknownColumns) {
        String id = "";
        int index = position;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String declared = string(object, "id");
            id = declared == null ? "" : declared;
            JsonElement indexElement = object.get("index");
            if (indexElement != null && indexElement.isJsonPrimitive()
                    && indexElement.getAsJsonPrimitive().isNumber()) {
                index = indexElement.getAsInt();
            }
            JsonElement status = object.get("status");
            JsonElement fields = object.get("fields");
            if (status != null && status.isJsonPrimitive() && fields != null && fields.isJsonObject()) {
                Map<String, String> values = new TreeMap<>();
                for (Map.Entry<String, JsonElement> field : fields.getAsJsonObject().entrySet()) {
                    InventoryColumn column = canonicalColumn(field.getKey());
                    JsonElement value = field.getValue();
                    if (column == null) {
                        unknownColumns.add(field.getKey());
                    } else if (value.isJsonPrimitive()) {
                        values.put(column.name(), value.getAsString());
                    }
                }
                values.computeIfPresent(InventoryColumn.FINDINGS.name(), (key, value) ->
                        IcsfInventorySnapshot.joinFindings(IcsfInventorySnapshot.splitFindings(value)));
                return new IcsfInventorySnapshot.Entry(id, index, status.getAsString(), values);
            }
        }
        warnings.add(IcsfText.of("icsf.diff.warn.unreadableEntry", position));
        return new IcsfInventorySnapshot.Entry(id, index, IcsfInventorySnapshot.STATUS_ERROR,
                Collections.emptyMap());
    }

    private static InventoryColumn canonicalColumn(String name) {
        for (InventoryColumn column : IcsfInventorySnapshot.COLUMNS) {
            if (column.name().equals(name)) return column;
        }
        return null;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
