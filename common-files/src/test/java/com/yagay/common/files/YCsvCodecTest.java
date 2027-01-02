package com.yagay.common.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class YCsvCodecTest {
    @Test public void roundTripsQuotedFieldsAndNewlines() throws Exception {
        List<List<String>> rows = Arrays.asList(
            Arrays.asList("name", "note"),
            Arrays.asList("a,b", "line1\nline2"),
            Arrays.asList("quote\"here", ""),
            Collections.singletonList("中文"));
        String encoded = YCsvCodec.format(rows);
        List<List<String>> decoded = YCsvCodec.parse(encoded);
        assertEquals(rows, decoded);
    }

    @Test public void handlesBomCrlfAndFormulaNeutralization() throws Exception {
        List<List<String>> rows = Collections.singletonList(Arrays.asList("=cmd", "-1"));
        String neutralized = YCsvCodec.format(rows, ',', true);
        assertEquals("'=cmd,'-1", neutralized);
        List<List<String>> decoded = YCsvCodec.parse("\uFEFFa,b\r\n1,2\r\n");
        assertEquals(2, decoded.size());
        assertEquals(Arrays.asList("1", "2"), decoded.get(1));
    }

    @Test public void rejectsMalformedQuotesAndLimits() {
        assertThrows(IOException.class, () -> YCsvCodec.parse("\"unterminated"));
        assertThrows(IllegalArgumentException.class, () -> YCsvCodec.format(Collections.singletonList(
            Collections.singletonList("x".repeat(YCsvCodec.MAX_CELL_CHARS + 1)))));
    }
}
