package com.cryptocarver.service;

import com.cryptocarver.model.BuildInfo;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.service.SessionExport.Datum;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * The session for programs. Its names do not change with the language, so that {@code steps[1].outputs.output.value} is
 * always the result of the second step.
 */
final class SessionJson {
    private SessionJson() { }

    static String write(SessionExport session) {
        JsonObject root = new JsonObject();
        root.addProperty("format", "cryptocarver-session");
        root.addProperty("version", 1);
        JsonObject about = new JsonObject();
        about.addProperty("source", session.chain() == null ? "history" : "session");
        if (session.chain() != null) {
            about.addProperty("id", session.chain().id());
            about.addProperty("created", session.chain().created());
        }
        about.addProperty("exported", session.exported());
        about.addProperty("application", BuildInfo.version());
        about.addProperty("containsKeys", session.hasKeys());
        root.add("session", about);
        JsonArray steps = new JsonArray();
        session.steps().forEach(step -> steps.add(step(step)));
        root.add("steps", steps);
        if (session.chain() != null) root.add("integrity", integrity(session));
        return new GsonBuilder().serializeNulls().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    private static JsonObject step(SessionExport.Step step) {
        SessionExport.Run run = step.run();
        JsonObject json = new JsonObject();
        json.addProperty("step", step.number());
        json.addProperty("title", run.title());
        json.addProperty("operation", run.operation());
        json.addProperty("time", run.time());
        // The message of an operation can quote a value, so it is only told beside all of them.
        if (run.status() != null && !run.status().isBlank() && step.data().stream().noneMatch(Datum::isHidden)) json.addProperty("status", run.status());
        if (!run.tags().isEmpty()) {
            JsonArray tags = new JsonArray();
            run.tags().forEach(tags::add);
            json.add("tags", tags);
        }
        json.add("inputs", data(step, Kind.INPUT));
        // What was chosen is only a name: there is nothing else to say of it.
        JsonObject settings = new JsonObject();
        for (Datum datum : step.of(Kind.SETTING)) {
            boolean check = "true".equals(datum.value()) || "false".equals(datum.value());
            if (check) settings.addProperty(datum.fact().id(), Boolean.valueOf(datum.value()));
            else settings.addProperty(datum.fact().id(), datum.value());
        }
        json.add("settings", settings);
        json.add("outputs", data(step, Kind.OUTPUT));
        Datum report = step.report();
        if (report != null) json.addProperty("report", report.value());
        return json;
    }

    private static JsonObject data(SessionExport.Step step, Kind kind) {
        JsonObject data = new JsonObject();
        for (Datum datum : step.of(kind)) {
            JsonObject json = new JsonObject();
            json.addProperty("name", datum.fact().name());
            json.addProperty("value", datum.value());
            if (datum.isHidden()) json.addProperty("hidden", true);
            json.addProperty("encoding", SessionExport.encoding(datum.fact()));
            if (datum.bytes() != null) json.addProperty("bytes", datum.bytes());
            if (datum.fact().classification() == Classification.SECRET) json.addProperty("secret", true);
            if (datum.from() != null) {
                JsonObject from = new JsonObject();
                from.addProperty("step", datum.from().step());
                from.addProperty("output", datum.from().fact().id());
                json.add("from", from);
            }
            data.add(datum.fact().id(), json);
        }
        return data;
    }

    private static JsonObject integrity(SessionExport session) {
        JsonObject integrity = new JsonObject();
        integrity.addProperty("algorithm", "SHA-256");
        integrity.addProperty("intact", session.chain().intact());
        JsonArray chain = new JsonArray();
        for (SessionExport.Step step : session.steps()) {
            JsonObject link = new JsonObject();
            link.addProperty("step", step.number());
            link.addProperty("id", step.run().id());
            link.addProperty("previousHash", step.run().previousHash());
            link.addProperty("hash", step.run().hash());
            chain.add(link);
        }
        integrity.add("steps", chain);
        return integrity;
    }
}
