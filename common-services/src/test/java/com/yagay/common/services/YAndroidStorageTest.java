package com.yagay.common.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class YAndroidStorageTest {
    @Test public void decodeUtf8RejectsEmptyAndMalformedInput() {
        assertThrows(IOException.class, () -> YAndroidStorage.decodeUtf8(new byte[0]));
        assertThrows(IOException.class, () -> YAndroidStorage.decodeUtf8(new byte[]{(byte) 0xc3, 0x28}));
        assertThrows(IOException.class, () -> YAndroidStorage.decodeUtf8(new byte[]{(byte) 0xe2, (byte) 0x82}));
    }

    @Test public void decodeUtf8AcceptsValidMultibyteText() throws Exception {
        String text = "设置" + new String(Character.toChars(0x1F600));
        assertEquals(text, YAndroidStorage.decodeUtf8(text.getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void validateUtf8TextFailsBeforeWrite() {
        assertThrows(IOException.class, () -> YAndroidStorage.validateUtf8Text("12345", 4));
        assertThrows(IllegalArgumentException.class, () -> YAndroidStorage.validateUtf8Text("1", 0));
        assertThrows(IllegalArgumentException.class, () -> YAndroidStorage.validateUtf8Text(null, 8));
    }
}
