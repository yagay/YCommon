package com.yagay.common.files;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Structured backup envelope for nested JSON and NDJSON payloads. Provides owner/schema checks,
 * canonical checksum, bounded depth/string/size limits and tamper detection without business schema. */
public final class YStructuredBackup {
    public static final String FORMAT = "ycommon.structured-backup";
    public static final String FORMAT_NDJSON = "ycommon.structured-backup.ndjson";
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public static final int MAX_DEPTH = 32;
    public static final int MAX_STRING_CHARS = 65_536;
    public static final int MAX_RECORDS = 10_000;

    public record Document(String owner, int schemaVersion, long createdAt, JSONObject payload, String checksum) {
        public Document {
            payload = copy(payload);
        }

        @Override public JSONObject payload() { return copy(payload); }
    }

    public record NdjsonDocument(String owner, int schemaVersion, long createdAt, List<JSONObject> records, String checksum) {
        public NdjsonDocument {
            List<JSONObject> copy = new ArrayList<>();
            if (records != null) for (JSONObject record : records) copy.add(copy(record));
            records = Collections.unmodifiableList(copy);
        }

        @Override public List<JSONObject> records() {
            List<JSONObject> copy = new ArrayList<>();
            for (JSONObject record : records) copy.add(copy(record));
            return Collections.unmodifiableList(copy);
        }
    }

    private YStructuredBackup() {}

    private static JSONObject copy(JSONObject value) {
        if (value == null) return new JSONObject();
        try { return new JSONObject(value.toString()); }
        catch (JSONException invalid) { throw new IllegalArgumentException("invalid JSON object", invalid); }
    }

    private static String owner(String value) {
        if (value == null || !value.matches("[a-z][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("owner");
        return value;
    }

    private static int version(int value) {
        if (value < 0 || value > 1_000_000) throw new IllegalArgumentException("schema version");
        return value;
    }

    public static String encode(String owner, int schemaVersion, JSONObject payload) throws IOException {
        owner(owner);
        version(schemaVersion);
        if (payload == null) throw new IllegalArgumentException("payload");
        String canonical = canonical(payload);
        if (canonical.length() > MAX_BYTES) throw new IOException("structured backup too large");
        JSONObject envelope = new JSONObject();
        try {
            envelope.put("format", FORMAT);
            envelope.put("owner", owner);
            envelope.put("schemaVersion", schemaVersion);
            envelope.put("createdAt", System.currentTimeMillis());
            envelope.put("checksum", sha256(canonical));
            envelope.put("payload", new JSONObject(canonical));
            String encoded = envelope.toString();
            if (encoded.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new IOException("structured backup too large");
            return encoded;
        } catch (JSONException invalid) {
            throw new IOException("cannot encode structured backup", invalid);
        }
    }

    public static Document decode(String raw, String owner, int expectedSchemaVersion) throws IOException {
        owner(owner);
        version(expectedSchemaVersion);
        if (raw == null || raw.isEmpty() || raw.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("structured backup size");
        try {
            JSONObject envelope = new JSONObject(raw);
            if (!FORMAT.equals(envelope.optString("format"))) throw new IOException("backup format");
            if (!owner.equals(envelope.optString("owner"))) throw new IOException("backup owner");
            int schemaVersion = envelope.optInt("schemaVersion", -1);
            if (schemaVersion != expectedSchemaVersion) throw new IOException("backup schema version");
            long createdAt = envelope.optLong("createdAt", -1);
            if (createdAt < 0) throw new IOException("backup timestamp");
            Object payloadValue = envelope.opt("payload");
            if (!(payloadValue instanceof JSONObject payload)) throw new IOException("backup payload");
            String canonical = canonical(payload);
            String expected = envelope.optString("checksum", "");
            if (expected.length() != 64 || !MessageDigest.isEqual(expected.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                    sha256(canonical).getBytes(StandardCharsets.US_ASCII)))
                throw new IOException("backup checksum");
            return new Document(owner, schemaVersion, createdAt, payload, expected);
        } catch (JSONException invalid) {
            throw new IOException("invalid structured backup", invalid);
        }
    }

    public static String encodeNdjson(String owner, int schemaVersion, List<JSONObject> records) throws IOException {
        owner(owner);
        version(schemaVersion);
        if (records == null || records.size() > MAX_RECORDS) throw new IOException("record limit");
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < records.size(); i++) {
            JSONObject record = records.get(i);
            if (record == null) throw new IllegalArgumentException("record");
            String canonical = canonical(record);
            if (canonical.length() > MAX_BYTES) throw new IOException("record too large");
            if (i > 0) body.append('\n');
            body.append(canonical);
        }
        if (body.length() > MAX_BYTES) throw new IOException("structured backup too large");
        String checksum = sha256(body.toString());
        JSONObject header = new JSONObject();
        try {
            header.put("format", FORMAT_NDJSON);
            header.put("owner", owner);
            header.put("schemaVersion", schemaVersion);
            header.put("createdAt", System.currentTimeMillis());
            header.put("count", records.size());
            header.put("checksum", checksum);
            String encoded = header + "\n" + body;
            if (encoded.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new IOException("structured backup too large");
            return encoded;
        } catch (JSONException invalid) {
            throw new IOException("cannot encode structured backup", invalid);
        }
    }

    public static NdjsonDocument decodeNdjson(String raw, String owner, int expectedSchemaVersion) throws IOException {
        owner(owner);
        version(expectedSchemaVersion);
        if (raw == null || raw.isEmpty() || raw.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("structured backup size");
        String[] lines = raw.split("\\n", -1);
        if (lines.length < 1) throw new IOException("empty NDJSON backup");
        try {
            JSONObject header = new JSONObject(lines[0]);
            if (!FORMAT_NDJSON.equals(header.optString("format"))) throw new IOException("backup format");
            if (!owner.equals(header.optString("owner"))) throw new IOException("backup owner");
            int schemaVersion = header.optInt("schemaVersion", -1);
            if (schemaVersion != expectedSchemaVersion) throw new IOException("backup schema version");
            int count = header.optInt("count", -1);
            if (count < 0 || count > MAX_RECORDS) throw new IOException("record limit");
            long createdAt = header.optLong("createdAt", -1);
            if (createdAt < 0) throw new IOException("backup timestamp");
            List<String> recordLines = new ArrayList<>();
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].isEmpty() && i == lines.length - 1 && recordLines.size() == count) continue;
                if (recordLines.size() >= MAX_RECORDS) throw new IOException("record limit");
                recordLines.add(lines[i]);
            }
            if (recordLines.size() != count) throw new IOException("record count mismatch");
            StringBuilder body = new StringBuilder();
            List<JSONObject> records = new ArrayList<>();
            for (int i = 0; i < recordLines.size(); i++) {
                String line = recordLines.get(i);
                if (line.isEmpty()) throw new IOException("empty NDJSON record");
                JSONObject record = new JSONObject(line);
                String canonical = canonical(record);
                if (i > 0) body.append('\n');
                body.append(canonical);
                records.add(record);
            }
            String expected = header.optString("checksum", "");
            if (expected.length() != 64 || !MessageDigest.isEqual(expected.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                    sha256(body.toString()).getBytes(StandardCharsets.US_ASCII)))
                throw new IOException("backup checksum");
            return new NdjsonDocument(owner, schemaVersion, createdAt, records, expected);
        } catch (JSONException invalid) {
            throw new IOException("invalid structured backup", invalid);
        }
    }

    public static String canonical(JSONObject value) throws IOException {
        if (value == null) throw new IllegalArgumentException("value");
        StringBuilder out = new StringBuilder();
        writeCanonical(value, out, 0);
        return out.toString();
    }

    private static void writeCanonical(Object value, StringBuilder out, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("JSON nesting limit");
        if (value == null || value == JSONObject.NULL) {
            out.append("null");
        } else if (value instanceof JSONObject object) {
            TreeSet<String> keys = new TreeSet<>();
            for (java.util.Iterator<String> it = object.keys(); it.hasNext(); ) keys.add(it.next());
            out.append('{');
            boolean first = true;
            for (String key : keys) {
                if (key.length() > 256) throw new IOException("JSON key limit");
                if (!first) out.append(',');
                first = false;
                out.append(JSONObject.quote(key)).append(':');
                writeCanonical(object.opt(key), out, depth + 1);
            }
            out.append('}');
        } else if (value instanceof JSONArray array) {
            out.append('[');
            for (int i = 0; i < array.length(); i++) {
                if (i > 0) out.append(',');
                writeCanonical(array.opt(i), out, depth + 1);
            }
            out.append(']');
        } else if (value instanceof String string) {
            if (string.length() > MAX_STRING_CHARS) throw new IOException("JSON string limit");
            out.append(JSONObject.quote(string));
        } else if (value instanceof Boolean bool) {
            out.append(bool.booleanValue());
        } else if (value instanceof Number number) {
            if (number instanceof Double d && !Double.isFinite(d)) throw new IOException("non-finite number");
            if (number instanceof Float f && !Float.isFinite(f)) throw new IOException("non-finite number");
            out.append(number.toString());
        } else {
            throw new IOException("unsupported JSON value");
        }
    }

    private static String sha256(String text) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("SHA-256 unavailable", unavailable);
        }
    }
}
