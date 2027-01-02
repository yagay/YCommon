package com.yagay.common.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.pm.ServiceInfo;
import org.junit.Test;

public class YForegroundTaskTest {
    @Test public void taskValidationAndProgressCopies() {
        YForegroundTask task = YForegroundTask.of("sync-1", YForegroundTask.Type.DATA_SYNC, "Sync", "Running")
            .withWakeLock(true)
            .withProgress(3, 10, false)
            .withText("Almost");
        assertEquals("sync-1", task.id());
        assertEquals(YForegroundTask.Type.DATA_SYNC, task.type());
        assertEquals(3, task.progress());
        assertEquals(10, task.maxProgress());
        assertTrue(task.wakeLock());
        assertFalse(task.indeterminate());
        assertEquals("Almost", task.text());
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, task.type().serviceType());
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            YForegroundTask.Type.MEDIA_PLAYBACK.serviceType());
        assertThrows(IllegalArgumentException.class, () -> YForegroundTask.of("bad id", YForegroundTask.Type.DATA_SYNC, "T", ""));
        assertThrows(IllegalArgumentException.class, () -> YForegroundTask.of("ok", YForegroundTask.Type.DATA_SYNC, " ", ""));
        assertThrows(IllegalArgumentException.class, () -> YForegroundTask.progress("ok", YForegroundTask.Type.DATA_SYNC, "T", "", 5, 2, false));
        assertThrows(IllegalArgumentException.class, () -> YForegroundTask.of("ok", null, "T", ""));
    }
}
