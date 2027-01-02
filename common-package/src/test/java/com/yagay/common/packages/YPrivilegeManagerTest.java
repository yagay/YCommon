package com.yagay.common.packages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class YPrivilegeManagerTest {
    @Test public void noneModeFailsClosed() {
        YPrivilegeManager manager = YPrivilegeManager.none();
        assertEquals(YPrivilegeManager.Mode.NONE, manager.mode());
        assertFalse(manager.available());
        YPrivilegeManager.Result result = manager.execute("id", 1000, 1024);
        assertFalse(result.ok());
        assertTrue(result.error().contains("none"));
        assertThrows(IllegalArgumentException.class, () -> manager.execute(" ", 1000, 1024));
        assertThrows(IllegalArgumentException.class, () -> manager.execute("id", 0, 1024));
        assertThrows(IllegalArgumentException.class, () -> manager.execute("id", 1000, 0));
    }

    @Test public void injectedShellIsBoundedAndSerialExecutorRuns() throws Exception {
        YPrivilegeManager.Shell fake = new YPrivilegeManager.Shell() {
            @Override public boolean available() { return true; }
            @Override public YPrivilegeManager.Result execute(String command, int timeoutMillis, int maxOutputBytes) {
                return new YPrivilegeManager.Result(true, 0, "out:" + command, "", false, "");
            }
        };
        YPrivilegeManager manager = new YPrivilegeManager(YPrivilegeManager.Mode.ROOT, fake);
        assertTrue(manager.available());
        assertEquals("out:id", manager.execute("id", 1000, 1024).stdout());
        try (YPrivilegeManager.SerialExecutor executor = new YPrivilegeManager.SerialExecutor(manager)) {
            YPrivilegeManager.Result result = executor.submit("whoami", 1000, 1024).get(2, TimeUnit.SECONDS);
            assertTrue(result.ok());
            assertEquals("out:whoami", result.stdout());
        }
    }

    @Test public void serialExecutorCloseCompletesQueuedFutures() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        YPrivilegeManager.Shell blocking = new YPrivilegeManager.Shell() {
            @Override public boolean available() { return true; }
            @Override public YPrivilegeManager.Result execute(String command, int timeoutMillis, int maxOutputBytes) {
                started.countDown();
                try { release.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                return new YPrivilegeManager.Result(true, 0, command, "", false, "");
            }
        };
        YPrivilegeManager.SerialExecutor executor =
            new YPrivilegeManager.SerialExecutor(new YPrivilegeManager(YPrivilegeManager.Mode.ROOT, blocking));
        try {
            CompletableFuture<YPrivilegeManager.Result> first = executor.submit("first", 1000, 1024);
            assertTrue(started.await(2, TimeUnit.SECONDS));
            CompletableFuture<YPrivilegeManager.Result> second = executor.submit("second", 1000, 1024);
            executor.close();
            assertFalse(second.get(2, TimeUnit.SECONDS).ok());
            assertTrue(second.get(2, TimeUnit.SECONDS).error().contains("closed"));
            assertFalse(first.get(2, TimeUnit.SECONDS).ok());
        } finally {
            release.countDown();
            executor.close();
        }
    }

    @Test public void packageAndVerifierHelpersValidateInputs() throws Exception {
        assertTrue(YAppCatalog.validPackageName("com.example.app"));
        assertFalse(YAppCatalog.validPackageName("bad"));
        assertFalse(YAppCatalog.validPackageName("com..bad"));
        YApkVerifier.Expected expected = new YApkVerifier.Expected("com.example.app", -1, "", "a".repeat(64));
        assertEquals("com.example.app", expected.packageName());
        assertThrows(IllegalArgumentException.class, () -> new YApkVerifier.Expected("bad", -1, "", "a".repeat(64)));
        assertThrows(IllegalArgumentException.class, () -> new YApkVerifier.Expected("com.example.app", -1, "", "short"));
        File file = Files.createTempFile("ycommon-apk", ".bin").toFile();
        try {
            Files.write(file.toPath(), new byte[]{1, 2, 3});
            String digest = YApkVerifier.digestFile(file);
            assertEquals(64, digest.length());
            assertEquals(digest, YApkVerifier.digestFile(file));
        } finally {
            file.delete();
        }
    }
}
