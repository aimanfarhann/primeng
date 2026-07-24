package com.sakai.backend.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV codec — no external dependency. Fields are comma
 * separated and double-quote quoted; a field is quoted when it contains a comma,
 * quote, or line break, and embedded quotes are doubled. Parsing accepts both
 * {@code \n} and {@code \r\n} line endings and quoted fields spanning commas or
 * newlines.
 */
public final class Csv {

    private Csv() {
    }

    /** Renders one row (no trailing newline). */
    public static String line(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(cells.get(i)));
        }
        return sb.toString();
    }

    private static String escape(String value) {
        String cell = value == null ? "" : value;
        boolean mustQuote = cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r");
        if (!mustQuote) {
            return cell;
        }
        return '"' + cell.replace("\"", "\"\"") + '"';
    }

    /** Parses a whole document into rows of fields. Blank trailing lines are ignored. */
    public static List<List<String>> parse(String content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStarted = false;
        int i = 0;
        int n = content.length();
        while (i < n) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i += 2;
                        continue;
                    }
                    inQuotes = false;
                    i++;
                    continue;
                }
                field.append(c);
                i++;
                continue;
            }
            if (c == '"') {
                inQuotes = true;
                fieldStarted = true;
                i++;
            } else if (c == ',') {
                current.add(field.toString());
                field.setLength(0);
                fieldStarted = true;
                i++;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < n && content.charAt(i + 1) == '\n') {
                    i++;
                }
                current.add(field.toString());
                field.setLength(0);
                if (fieldStarted || current.size() > 1) {
                    rows.add(current);
                }
                current = new ArrayList<>();
                fieldStarted = false;
                i++;
            } else {
                field.append(c);
                fieldStarted = true;
                i++;
            }
        }
        if (fieldStarted || field.length() > 0 || !current.isEmpty()) {
            current.add(field.toString());
            rows.add(current);
        }
        return rows;
    }
}
