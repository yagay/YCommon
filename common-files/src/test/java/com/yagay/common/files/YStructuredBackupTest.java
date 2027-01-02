package com.yagay.common.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class YStructuredBackupTest {
    @Test public void roundTripNestedJsonAndDetectsTamper() throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("enabled", true);
        payload.put("count", 3);
        JSONArray items = new JSONArray();
        JSONObject item = new JSONObject();
        item.put("name", "alpha");
        item.put("nested", new JSONObject().put("value", "ok"));
        items.put(item);
        payload.put("items", items);
        String encoded = YStructuredBackup.encode("myapp", 2, payload);
        YStructuredBackup.Document decoded = YStructuredBackup.decode(encoded, "myapp", 2);
        assertEquals("myapp", decoded.owner());
        assertEquals(2, decoded.schemaVersion());
        assertEquals("alpha", decoded.payload().getJSONArray("items").getJSONObject(0).getString("name"));
        assertThrows(IOException.class, () -> YStructuredBackup.decode(encoded, "other", 2));
        assertThrows(IOException.class, () -> YStructuredBackup.decode(encoded, "myapp", 3));
        String tampered = encoded.replace("alpha", "omega");
        assertThrows(IOException.class, () -> YStructuredBackup.decode(tampered, "myapp", 2));
    }

    @Test public void ndjsonRoundTripAndTamperDetection() throws Exception {
        JSONObject first = new JSONObject().put("id", 1).put("name", "one");
        JSONObject second = new JSONObject().put("id", 2).put("name", "two");
        String encoded = YStructuredBackup.encodeNdjson("myapp", 1, Arrays.asList(first, second));
        YStructuredBackup.NdjsonDocument decoded = YStructuredBackup.decodeNdjson(encoded, "myapp", 1);
        assertEquals(2, decoded.records().size());
        assertEquals("two", decoded.records().get(1).getString("name"));
        assertThrows(IOException.class, () -> YStructuredBackup.decodeNdjson(encoded.replace("two", "bad"), "myapp", 1));
        assertThrows(IOException.class, () -> YStructuredBackup.decodeNdjson(encoded, "other", 1));
    }

    @Test public void limitsAndInvalidPayloadsFailClosed() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> YStructuredBackup.encode("Bad Owner", 1, new JSONObject()));
        assertThrows(IllegalArgumentException.class, () -> YStructuredBackup.encode("myapp", -1, new JSONObject()));
        JSONObject deep = new JSONObject();
        JSONObject current = deep;
        for (int i = 0; i < YStructuredBackup.MAX_DEPTH + 2; i++) {
            JSONObject next = new JSONObject();
            current.put("child", next);
            current = next;
        }
        assertThrows(IOException.class, () -> YStructuredBackup.canonical(deep));
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < YStructuredBackup.MAX_STRING_CHARS + 1; i++) big.append('x');
        assertThrows(IOException.class, () -> YStructuredBackup.canonical(new JSONObject().put("big", big.toString())));
    }
}
