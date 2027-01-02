package com.yagay.common.services.hosted;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import org.junit.Test;

public class YHostedCapabilityBrokerTest {
    @Test public void operationValidatesAndCopiesAllowlist() {
        LinkedHashSet<String> actions = new LinkedHashSet<>(Arrays.asList("status", "start"));
        YHostedCapabilityBroker.Operation operation =
                new YHostedCapabilityBroker.Operation("diag.perfetto", "ydiag", "root", actions);
        actions.add("stop");
        assertEquals("diag.perfetto", operation.code());
        assertEquals("ydiag", operation.pluginId());
        assertEquals("root", operation.capability());
        assertTrue(operation.actions().contains("status"));
        assertFalse(operation.actions().contains("stop"));
        assertThrows(UnsupportedOperationException.class, () -> operation.actions().add("stop"));
    }

    @Test public void operationRejectsInvalidDescriptors() {
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("bad code", "plugin", null, Collections.singleton("status")));
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("op", "Plugin", null, Collections.singleton("status")));
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("op", "plugin", "Bad", Collections.singleton("status")));
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("op", "plugin", null, Collections.emptySet()));
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("op", "plugin", null, Collections.singleton("bad action")));
        LinkedHashSet<String> tooMany = new LinkedHashSet<>();
        for (int i = 0; i < 33; i++) tooMany.add("action" + i);
        assertThrows(IllegalArgumentException.class, () ->
                new YHostedCapabilityBroker.Operation("op", "plugin", null, tooMany));
    }

    @Test public void transportBoundsAreStable() {
        assertEquals("ycommon.capability", YHostedCapabilityTransport.TOPIC);
        assertEquals("ycommon.capability", YHostedCapabilityTransport.SCOPE);
        assertEquals(4L * 1024 * 1024, YHostedCapabilityTransport.CACHE_BYTES);
        assertEquals(64, YHostedCapabilityTransport.CACHE_ENTRIES);
        assertTrue(YHostedCapabilityTransport.CALL_TIMEOUT_MS > 0);
        assertEquals("ydiag:diag.perfetto.done", YHostedCapabilityTransport.doneKey("ydiag", "diag.perfetto"));
        assertNotEquals(YHostedCapabilityTransport.doneKey("ydiag", "diag.perfetto"),
            YHostedCapabilityTransport.doneKey("yother", "diag.perfetto"));
        assertThrows(IllegalArgumentException.class, () -> YHostedCapabilityTransport.doneKey("Bad", "op"));
        assertThrows(IllegalArgumentException.class, () -> YHostedCapabilityTransport.doneKey("ok", "bad code"));
    }
}
