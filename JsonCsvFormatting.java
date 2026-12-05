import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JsonCsvFormatting {

    private static final String SAMPLE_JSON = """
            [
              {"id": 101, "name": "Node Alpha", "role": "router, edge", "active": true},
              {"id": 102, "name": "Node Beta", "role": "logger", "active": false, "notes": "Needs \\"TLS\\" check"},
              {"id": 103, "name": "Node Gamma", "active": true}
            ]
            """;

    public static void main(String[] args) {
        String rawJson;

        if (args.length > 0) {
            Path inputPath = Path.of(args[0]);
            try {
                rawJson = Files.readString(inputPath, StandardCharsets.UTF_8);
            } catch (IOException e) {
                System.err.println("Failed to read file '" + inputPath + "': " + e.getMessage());
                return;
            }
        } else {
            System.out.println("# No input file supplied; formatting built-in sample JSON");
            rawJson = SAMPLE_JSON;
        }

        try {
            List<Map<String, String>> records = parseJsonObjectArray(rawJson);
            String csv = toCsv(records);

            if (args.length >= 2) {
                Path outputPath = Path.of(args[1]);
                Files.writeString(outputPath, csv, StandardCharsets.UTF_8);
                System.out.println("Wrote " + records.size() + " rows to " + outputPath);
            } else {
                System.out.print(csv);
            }
        } catch (IllegalArgumentException e) {
            System.err.println("JSON formatting error: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Failed to write output file: " + e.getMessage());
        }
    }

    private static List<Map<String, String>> parseJsonObjectArray(String json) {
        String trimmed = json == null ? "" : json.trim();
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            throw new IllegalArgumentException("Expected a top-level JSON array [...]");
        }

        String inner = trimmed.substring(1, trimmed.length() - 1).trim();
        List<Map<String, String>> rows = new ArrayList<>();
        if (inner.isEmpty()) {
            return rows;
        }

        List<String> objectChunks = splitTopLevelObjects(inner);
        for (int i = 0; i < objectChunks.size(); i++) {
            rows.add(parseFlatJsonObject(objectChunks.get(i), i + 1));
        }
        return rows;
    }

    private static List<String> splitTopLevelObjects(String inner) {
        List<String> chunks = new ArrayList<>();
        boolean inQuotes = false;
        boolean escaping = false;
        int braceDepth = 0;
        int start = 0;

        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (escaping) {
                escaping = false;
                continue;
            }
            if (c == '\\' && inQuotes) {
                escaping = true;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (!inQuotes) {
                if (c == '{') {
                    braceDepth++;
                } else if (c == '}') {
                    braceDepth--;
                    if (braceDepth < 0) {
                        throw new IllegalArgumentException("Unmatched '}' in JSON array");
                    }
                } else if (c == ',' && braceDepth == 0) {
                    chunks.add(inner.substring(start, i).trim());
                    start = i + 1;
                }
            }
        }

        if (inQuotes || braceDepth != 0) {
            throw new IllegalArgumentException("Malformed braces or unclosed quotes in JSON array");
        }

        chunks.add(inner.substring(start).trim());
        return chunks;
    }

    private static Map<String, String> parseFlatJsonObject(String objText, int recordNumber) {
        String trimmed = objText.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw new IllegalArgumentException("Record #" + recordNumber + " is not a JSON object {...}");
        }

        String body = trimmed.substring(1, trimmed.length() - 1).trim();
        Map<String, String> map = new LinkedHashMap<>();
        if (body.isEmpty()) {
            return map;
        }

        List<String> pairs = splitTopLevelPairs(body, recordNumber);
        for (String pair : pairs) {
            int colonIndex = findTopLevelColon(pair, recordNumber);
            String rawKey = pair.substring(0, colonIndex).trim();
            String rawVal = pair.substring(colonIndex + 1).trim();

            String key = unquoteJsonString(rawKey, "key in record #" + recordNumber);
            String value = parseJsonScalar(rawVal, key, recordNumber);
            map.put(key, value);
        }
        return map;
    }

    private static List<String> splitTopLevelPairs(String body, int recordNumber) {
        List<String> pairs = new ArrayList<>();
        boolean inQuotes = false;
        boolean escaping = false;
        int start = 0;

        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (escaping) {
                escaping = false;
                continue;
            }
            if (c == '\\' && inQuotes) {
                escaping = true;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                pairs.add(body.substring(start, i).trim());
                start = i + 1;
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("Unterminated string in record #" + recordNumber);
        }
        pairs.add(body.substring(start).trim());
        return pairs;
    }

    private static int findTopLevelColon(String pair, int recordNumber) {
        boolean inQuotes = false;
        boolean escaping = false;

        for (int i = 0; i < pair.length(); i++) {
            char c = pair.charAt(i);
            if (escaping) {
                escaping = false;
                continue;
            }
            if (c == '\\' && inQuotes) {
                escaping = true;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ':' && !inQuotes) {
                return i;
            }
        }
        throw new IllegalArgumentException("Missing ':' in field pair in record #" + recordNumber);
    }

    private static String parseJsonScalar(String rawVal, String key, int recordNumber) {
        if (rawVal.startsWith("\"")) {
            return unquoteJsonString(rawVal, "value for '" + key + "' in record #" + recordNumber);
        }
        if ("null".equals(rawVal)) {
            return "";
        }
        if ("true".equals(rawVal) || "false".equals(rawVal) || rawVal.matches("-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) {
            return rawVal;
        }
        throw new IllegalArgumentException(
                "Unsupported or invalid value for '" + key + "' in record #" + recordNumber + ": " + rawVal
        );
    }

    private static String unquoteJsonString(String token, String context) {
        if (token.length() < 2 || !token.startsWith("\"") || !token.endsWith("\"")) {
            throw new IllegalArgumentException("Expected quoted string for " + context + ", got: " + token);
        }

        StringBuilder sb = new StringBuilder();
        boolean escaping = false;
        for (int i = 1; i < token.length() - 1; i++) {
            char c = token.charAt(i);
            if (escaping) {
                switch (c) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    default -> throw new IllegalArgumentException("Invalid escape \\" + c + " in " + context);
                }
                escaping = false;
            } else if (c == '\\') {
                escaping = true;
            } else {
                sb.append(c);
            }
        }

        if (escaping) {
            throw new IllegalArgumentException("Trailing backslash in " + context);
        }
        return sb.toString();
    }

    private static String toCsv(List<Map<String, String>> rows) {
        if (rows.isEmpty()) {
            return "";
        }

        Set<String> headers = new LinkedHashSet<>();
        for (Map<String, String> row : rows) {
            headers.addAll(row.keySet());
        }

        List<String> headerList = new ArrayList<>(headers);
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < headerList.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(escapeCsvField(headerList.get(i)));
        }
        out.append(System.lineSeparator());

        for (Map<String, String> row : rows) {
            for (int i = 0; i < headerList.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                String val = row.getOrDefault(headerList.get(i), "");
                out.append(escapeCsvField(val));
            }
            out.append(System.lineSeparator());
        }

        return out.toString();
    }

   private static String escapeCsvField(String field) {
        String safe = field == null ? "" : field;
        boolean needsQuotes = safe.indexOf(',') >= 0
                || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0
                || safe.indexOf('\r') >= 0;

        if (!needsQuotes) {
            return safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
