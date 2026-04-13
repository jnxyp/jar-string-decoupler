package net.jnxyp.jarstringdecoupler.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class JsonReportWriter {
    public void write(RewriteReport report, Path path) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, toJson(report), StandardCharsets.UTF_8);
    }

    public String toJson(RewriteReport report) {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        field(json, "input", report.input() == null ? null : report.input().toString(), 1, true);
        field(json, "output", report.output() == null ? null : report.output().toString(), 1, true);
        field(json, "mode", report.mode(), 1, true);
        number(json, "classesProcessed", report.classesProcessed(), 1, true);
        number(json, "classesModified", report.classesModified(), 1, true);
        number(json, "stringLdcSites", report.stringLdcSites(), 1, true);
        number(json, "newUtf8Constants", report.newUtf8Constants(), 1, true);
        number(json, "newStringConstants", report.newStringConstants(), 1, true);
        number(json, "ldcSitesRewritten", report.ldcSitesRewritten(), 1, true);
        stringArray(json, "warnings", report.warnings(), 1, true);
        indent(json, 1).append("\"classes\": [\n");
        for (int i = 0; i < report.classes().size(); i++) {
            classJson(json, report.classes().get(i), 2);
            if (i + 1 < report.classes().size()) {
                json.append(',');
            }
            json.append('\n');
        }
        indent(json, 1).append("]\n");
        json.append("}\n");
        return json.toString();
    }

    private void classJson(StringBuilder json, ClassReport report, int depth) {
        indent(json, depth).append("{\n");
        field(json, "path", report.path(), depth + 1, true);
        bool(json, "modified", report.modified(), depth + 1, true);
        number(json, "majorVersion", report.majorVersion(), depth + 1, true);
        number(json, "constantPoolCountBefore", report.constantPoolCountBefore(), depth + 1, true);
        number(json, "constantPoolCountAfter", report.constantPoolCountAfter(), depth + 1, true);
        number(json, "stringLdcSites", report.stringLdcSites(), depth + 1, true);
        number(json, "sharedStringConstants", report.sharedStringConstants(), depth + 1, true);
        number(json, "utf8SharedByStrings", report.utf8SharedByStrings(), depth + 1, true);
        number(json, "utf8SharedWithMetadata", report.utf8SharedWithMetadata(), depth + 1, true);
        number(json, "ldcUtf8SharedByStrings", report.ldcUtf8SharedByStrings(), depth + 1, true);
        number(json, "ldcUtf8SharedWithMetadata", report.ldcUtf8SharedWithMetadata(), depth + 1, true);
        number(json, "newUtf8Constants", report.newUtf8Constants(), depth + 1, true);
        number(json, "newStringConstants", report.newStringConstants(), depth + 1, true);
        number(json, "ldcSitesRewritten", report.ldcSitesRewritten(), depth + 1, true);
        number(json, "ldcToLdcWConversions", report.ldcToLdcWConversions(), depth + 1, true);
        stringArray(json, "warnings", report.warnings(), depth + 1, false);
        indent(json, depth).append('}');
    }

    private void field(StringBuilder json, String name, String value, int depth, boolean comma) {
        indent(json, depth).append('"').append(name).append("\": ");
        if (value == null) {
            json.append("null");
        } else {
            json.append('"').append(escape(value)).append('"');
        }
        appendComma(json, comma);
    }

    private void number(StringBuilder json, String name, int value, int depth, boolean comma) {
        indent(json, depth).append('"').append(name).append("\": ").append(value);
        appendComma(json, comma);
    }

    private void bool(StringBuilder json, String name, boolean value, int depth, boolean comma) {
        indent(json, depth).append('"').append(name).append("\": ").append(value);
        appendComma(json, comma);
    }

    private void stringArray(StringBuilder json, String name, Iterable<String> values, int depth, boolean comma) {
        indent(json, depth).append('"').append(name).append("\": [");
        boolean first = true;
        for (String value : values) {
            if (!first) {
                json.append(", ");
            }
            json.append('"').append(escape(value)).append('"');
            first = false;
        }
        json.append(']');
        appendComma(json, comma);
    }

    private void appendComma(StringBuilder json, boolean comma) {
        if (comma) {
            json.append(',');
        }
        json.append('\n');
    }

    private StringBuilder indent(StringBuilder json, int depth) {
        return json.append("  ".repeat(depth));
    }

    private String escape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) ch));
                    } else {
                        escaped.append(ch);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
