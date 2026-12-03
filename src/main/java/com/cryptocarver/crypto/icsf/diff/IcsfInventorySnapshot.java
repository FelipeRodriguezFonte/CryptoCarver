package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.InventoryRow;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A saved inventory, reduced to what is needed to compare it with another one later.
 *
 * <p>It holds the declared label of every token (its {@code id}) and the countable verdict
 * codes of the single-token analyser. It never holds token bytes, hexadecimal, Control
 * Vectors, TVVs or MKVPs, and no translated text: two snapshots taken in different
 * languages are identical.</p>
 *
 * @param schema        always {@link #SCHEMA}
 * @param schemaVersion always {@link #VERSION}; any other value is refused when reading
 * @param generated     when the batch report behind it was produced
 * @param origin        the {@code Origin} wire value the batch was analysed with
 * @param entries       one per token, in batch order
 */
public record IcsfInventorySnapshot(String schema, int schemaVersion, String generated,
                                    String origin, List<Entry> entries) {

    public static final String SCHEMA = "cryptocarver.icsf-inventory-snapshot";
    public static final int VERSION = 1;

    public static final String STATUS_OK = "OK";
    public static final String STATUS_ERROR = "ERROR";

    /** Separator of the finding codes inside {@code fields["FINDINGS"]}. */
    public static final String FINDING_SEPARATOR = ";";

    /**
     * The columns a snapshot carries, in the order they are written and compared. Everything
     * else in an inventory row is either the token itself (BYTES), a secret-derived value
     * (CONTROL_VECTOR, TVV, MKVP) or position and identity (INDEX, LABEL, STATUS), and stays out.
     */
    public static final List<InventoryColumn> COLUMNS = List.of(
            InventoryColumn.FAMILY, InventoryColumn.SCOPE, InventoryColumn.ALGORITHM,
            InventoryColumn.KEY_TYPE, InventoryColumn.KEY_LENGTH,
            InventoryColumn.EFFECTIVE_STRENGTH, InventoryColumn.MATERIAL,
            InventoryColumn.WRAPPING, InventoryColumn.EXPORTABLE,
            InventoryColumn.WARNINGS, InventoryColumn.FINDINGS);

    public IcsfInventorySnapshot {
        generated = generated == null ? "" : generated;
        origin = origin == null ? "" : origin;
        entries = List.copyOf(entries);
    }

    /**
     * One token of the snapshot.
     *
     * @param id     the label declared ahead of the token, stripped; empty when there was none
     * @param index  position in the original batch, 1-based; informational, never used to match
     * @param status {@link #STATUS_OK} or {@link #STATUS_ERROR}
     * @param fields canonical codes by {@link InventoryColumn} name; FINDINGS is the sorted,
     *               {@value #FINDING_SEPARATOR}-separated list of codes, or {@code "-"}
     */
    public record Entry(String id, int index, String status, Map<String, String> fields) {

        public Entry {
            id = id == null ? "" : id.strip();
            status = STATUS_OK.equals(status) ? STATUS_OK : STATUS_ERROR;
            fields = Collections.unmodifiableMap(new TreeMap<>(fields == null ? Map.of() : fields));
        }

        public boolean ok() {
            return STATUS_OK.equals(status);
        }

        /** The value of a column, or {@code "-"} when the snapshot does not carry it. */
        public String field(InventoryColumn column) {
            return fields.getOrDefault(column.name(), InventoryRow.NONE);
        }

        /** The finding codes, sorted and without repeats. */
        public List<String> findings() {
            return splitFindings(field(InventoryColumn.FINDINGS));
        }
    }

    /** Parses the stored FINDINGS value into a sorted list of distinct codes. */
    public static List<String> splitFindings(String value) {
        TreeSet<String> out = new TreeSet<>();
        if (value == null) return new ArrayList<>();
        for (String piece : value.split(FINDING_SEPARATOR)) {
            String code = piece.strip();
            if (!code.isEmpty() && !InventoryRow.NONE.equals(code)) out.add(code);
        }
        return new ArrayList<>(out);
    }

    /** The inverse of {@link #splitFindings}: sorted, distinct, or {@code "-"} when empty. */
    public static String joinFindings(Collection<String> codes) {
        TreeSet<String> sorted = new TreeSet<>(codes);
        sorted.remove(InventoryRow.NONE);
        sorted.remove("");
        return sorted.isEmpty() ? InventoryRow.NONE : String.join(FINDING_SEPARATOR, sorted);
    }
}
