package com.yagay.common.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;

public class YSyncQueueTest {
    @Test public void enqueueDeduplicatesByKeyAndDrainsSuccess() throws Exception {
        File dir = Files.createTempDirectory("ycommon-sync").toFile();
        File journal = new File(dir, "queue.json");
        try (YSyncQueue queue = new YSyncQueue(journal)) {
            String first = queue.enqueue("upload", "{\"a\":1}", "key-1");
            String duplicate = queue.enqueue("upload", "{\"a\":2}", "key-1");
            assertEquals(first, duplicate);
            assertEquals(1, queue.size());
            assertEquals(1, queue.pendingCount());
            YSyncQueue.DrainReport report = queue.drain(operation -> YSyncQueue.Outcome.success(), 10);
            assertEquals(1, report.processed());
            assertEquals(1, report.succeeded());
            assertEquals(YSyncQueue.State.DONE, queue.operation(first).state());
            assertEquals(1, queue.operation(first).attempts());
            assertEquals(0, queue.pendingCount());
        } finally {
            delete(dir);
        }
    }

    @Test public void retryBackoffConflictAndPersistenceWork() throws Exception {
        File dir = Files.createTempDirectory("ycommon-sync-retry").toFile();
        File journal = new File(dir, "queue.json");
        AtomicLong clock = new AtomicLong(1_000_000L);
        AtomicInteger calls = new AtomicInteger();
        try (YSyncQueue queue = new YSyncQueue(journal, 60_000, clock::get)) {
            String retryId = queue.enqueue("upload", "payload", "retry-key");
            YSyncQueue.DrainReport first = queue.drain(operation -> {
                calls.incrementAndGet();
                return YSyncQueue.Outcome.retry("offline");
            }, 10);
            assertEquals(1, first.retried());
            assertEquals(YSyncQueue.State.PENDING, queue.operation(retryId).state());
            assertEquals(clock.get() + 1000, queue.operation(retryId).nextAttemptAt());
            assertEquals(0, queue.drain(operation -> YSyncQueue.Outcome.success(), 10).processed());
            clock.addAndGet(1000);
            YSyncQueue.DrainReport second = queue.drain(operation -> {
                calls.incrementAndGet();
                return YSyncQueue.Outcome.conflict("remote changed");
            }, 10);
            assertEquals(1, second.conflicts());
            assertEquals(YSyncQueue.State.CONFLICT, queue.operation(retryId).state());
            assertEquals("remote changed", queue.operation(retryId).conflictDetail());
            assertTrue(queue.resolveConflict(retryId, false));
            assertEquals(YSyncQueue.State.DONE, queue.operation(retryId).state());
            String other = queue.enqueue("delete", "p", "other-key");
            assertEquals(2, calls.get());
            queue.close();
            try (YSyncQueue reloaded = new YSyncQueue(journal)) {
                assertEquals(2, reloaded.size());
                assertNotNull(reloaded.list(YSyncQueue.State.DONE));
            }
        } finally {
            delete(dir);
        }
    }

    @Test public void failedOperationsRequireManualRetryAndJournalRejectsCorruption() throws Exception {
        File dir = Files.createTempDirectory("ycommon-sync-fail").toFile();
        File journal = new File(dir, "queue.json");
        try (YSyncQueue queue = new YSyncQueue(journal)) {
            String id = queue.enqueue("upload", "payload", "");
            YSyncQueue.DrainReport report = queue.drain(operation -> YSyncQueue.Outcome.failure("bad"), 10);
            assertEquals(1, report.failed());
            assertEquals(YSyncQueue.State.FAILED, queue.operation(id).state());
            assertEquals(0, queue.pendingCount());
            assertTrue(queue.retry(id));
            assertEquals(YSyncQueue.State.PENDING, queue.operation(id).state());
            assertTrue(queue.remove(id));
            assertFalse(queue.remove(id));
        } finally {
            delete(dir);
        }
        File bad = new File(Files.createTempDirectory("ycommon-sync-bad").toFile(), "bad.json");
        Files.writeString(bad.toPath(), "{not json");
        assertThrows(IOException.class, () -> new YSyncQueue(bad));
        delete(bad.getParentFile());
    }

    @Test public void persistFailureRollsBackMemoryAndCloseRejectsWrites() throws Exception {
        File dir = Files.createTempDirectory("ycommon-sync-rollback").toFile();
        File journal = new File(dir, "queue.json");
        assertTrue(journal.mkdir());
        File keep = new File(journal, "keep");
        Files.writeString(keep.toPath(), "x");
        try (YSyncQueue queue = new YSyncQueue(journal)) {
            assertThrows(IOException.class, () -> queue.enqueue("upload", "payload", "key"));
            assertEquals(0, queue.size());
            assertEquals(0, queue.pendingCount());
            queue.close();
            assertThrows(IOException.class, () -> queue.enqueue("upload", "payload", "key2"));
            assertEquals(0, queue.size());
        } finally {
            delete(dir);
        }
    }

    private static void delete(File file) {
        if (file == null) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }
}
