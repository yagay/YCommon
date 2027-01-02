package com.yagay.common.services;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import org.junit.Test;

public class YTransferQueueTest {
    private static String sha256(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder out = new StringBuilder();
        for (byte b : digest) out.append(String.format("%02x", b & 0xff));
        return out.toString();
    }

    private static ServerSocket serve(byte[] payload, int responses, String expectedHeader,
                                      AtomicInteger requests, CountDownLatch seen) throws Exception {
        ServerSocket server = new ServerSocket(0);
        Thread thread = new Thread(() -> {
            try {
                for (int index = 0; index < responses; index++) {
                    try (Socket socket = server.accept()) {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                        String headerValue = null;
                        String line;
                        while ((line = reader.readLine()) != null && !line.isEmpty()) {
                            if (line.toLowerCase().startsWith("x-test:")) headerValue = line.substring(7).trim();
                        }
                        requests.incrementAndGet();
                        OutputStream out = socket.getOutputStream();
                        if (index == 0 && responses > 1) {
                            out.write("HTTP/1.1 500 Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                        } else {
                            out.write(("HTTP/1.1 200 OK\r\nContent-Length: " + payload.length
                                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                            out.write(payload);
                        }
                        out.flush();
                        if (expectedHeader != null && !expectedHeader.equals(headerValue)) throw new AssertionError("header mismatch");
                        seen.countDown();
                    }
                }
            } catch (Exception ignored) {
                seen.countDown();
            } finally {
                try { server.close(); } catch (Exception ignored) {}
            }
        }, "ycommon-transfer-test");
        thread.setDaemon(true);
        thread.start();
        return server;
    }

    @Test public void headersChecksumAndCompletionCallbackWork() throws Exception {
        byte[] payload = "app transfer payload".getBytes(StandardCharsets.UTF_8);
        String digest = sha256(payload);
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch seen = new CountDownLatch(1);
        ServerSocket server = serve(payload, 1, "secret", requests, seen);
        File directory = Files.createTempDirectory("ycommon-app-transfer").toFile();
        File destination = new File(directory, "file.bin");
        AtomicReference<Boolean> callback = new AtomicReference<>();
        try (YTransferQueue queue = new YTransferQueue(new OkHttpClient(), () -> true, null)) {
            CountDownLatch done = new CountDownLatch(1);
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/file.bin", destination, "file",
                Collections.singletonMap("X-Test", "secret"), digest, 1, 0, 1024 * 1024, file -> callback.set(true), (task, success) -> done.countDown());
            assertNotNull(id);
            assertTrue(seen.await(5, TimeUnit.SECONDS));
            assertTrue(done.await(5, TimeUnit.SECONDS));
            YTransferQueue.Task task = queue.task(id);
            assertEquals(YTransferQueue.State.COMPLETED, task.state());
            assertEquals(digest, task.sha256());
            assertEquals(true, callback.get());
            assertArrayEquals(payload, Files.readAllBytes(destination.toPath()));
            assertEquals(1, requests.get());
        } finally {
            server.close();
            destination.delete();
            directory.delete();
        }
    }

    @Test public void networkGateClosedMidStreamFailsInsteadOfStuckRunning() throws Exception {
        byte[] payload = new byte[1024 * 1024];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) (i * 31);
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch seen = new CountDownLatch(1);
        ServerSocket server = serve(payload, 1, null, requests, seen);
        File directory = Files.createTempDirectory("ycommon-app-gate").toFile();
        File destination = new File(directory, "gate.bin");
        AtomicBoolean gate = new AtomicBoolean(true);
        try (YTransferQueue queue = new YTransferQueue(new OkHttpClient(), gate::get, null)) {
            CountDownLatch done = new CountDownLatch(1);
            queue.setListener(task -> {
                if (task.bytes() > 0 && task.state() == YTransferQueue.State.RUNNING) gate.set(false);
            });
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/gate.bin", destination, "gate",
                null, "", 1, 0, 0, null, (task, success) -> done.countDown());
            assertTrue(done.await(5, TimeUnit.SECONDS));
            YTransferQueue.Task task = queue.task(id);
            assertEquals(YTransferQueue.State.FAILED, task.state());
            assertTrue(task.error().contains("Internet access denied"));
        } finally {
            server.close();
            destination.delete();
            directory.delete();
        }
    }

    @Test public void checksumMismatchFailsClosedAndAutoRetryRepeats() throws Exception {
        byte[] payload = "retry payload".getBytes(StandardCharsets.UTF_8);
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch seen = new CountDownLatch(1);
        ServerSocket server = serve(payload, 2, null, requests, seen);
        File directory = Files.createTempDirectory("ycommon-app-retry").toFile();
        File destination = new File(directory, "retry.bin");
        try (YTransferQueue queue = new YTransferQueue(new OkHttpClient(), () -> true, null)) {
            CountDownLatch done = new CountDownLatch(1);
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/retry.bin", destination, "retry",
                null, "", 2, 0, 0, null, (task, success) -> done.countDown());
            assertTrue(seen.await(5, TimeUnit.SECONDS));
            assertTrue(done.await(5, TimeUnit.SECONDS));
            YTransferQueue.Task task = queue.task(id);
            assertEquals(YTransferQueue.State.COMPLETED, task.state());
            assertEquals(2, task.attempts());
            assertEquals(2, requests.get());
        } finally {
            server.close();
            destination.delete();
            directory.delete();
        }
        AtomicInteger mismatchRequests = new AtomicInteger();
        CountDownLatch mismatchSeen = new CountDownLatch(1);
        ServerSocket mismatchServer = serve(payload, 1, null, mismatchRequests, mismatchSeen);
        File mismatchDirectory = Files.createTempDirectory("ycommon-app-checksum").toFile();
        File mismatchFile = new File(mismatchDirectory, "bad.bin");
        try (YTransferQueue queue = new YTransferQueue()) {
            CountDownLatch done = new CountDownLatch(1);
            String id = queue.enqueue("http://127.0.0.1:" + mismatchServer.getLocalPort() + "/bad.bin", mismatchFile, "bad",
                null, "0".repeat(64), 1, 0, 0, null, (task, success) -> done.countDown());
            assertTrue(mismatchSeen.await(5, TimeUnit.SECONDS));
            assertTrue(done.await(5, TimeUnit.SECONDS));
            YTransferQueue.Task task = queue.task(id);
            assertEquals(YTransferQueue.State.FAILED, task.state());
            assertTrue(task.error().contains("checksum"));
            assertTrue(!mismatchFile.exists() || mismatchFile.length() == 0);
        } finally {
            mismatchServer.close();
            mismatchFile.delete();
            mismatchDirectory.delete();
        }
        assertEquals("1.0 KB", YTransferQueue.humanBytes(1024));
    }
    private static ServerSocket serveRanges(byte[] payload, AtomicInteger rangeRequests) throws Exception {
        ServerSocket server = new ServerSocket(0);
        Thread thread = new Thread(() -> {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    Thread worker = new Thread(() -> {
                        try (socket) {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                            String requestLine = reader.readLine();
                            if (requestLine == null) return;
                            String range = null;
                            String line;
                            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                                if (line.toLowerCase(Locale.ROOT).startsWith("range:")) range = line.substring(6).trim();
                            }
                            OutputStream out = socket.getOutputStream();
                            if (requestLine.startsWith("HEAD ")) {
                                out.write(("HTTP/1.1 200 OK\r\nAccept-Ranges: bytes\r\nContent-Length: " + payload.length
                                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                                out.flush();
                                return;
                            }
                            if (range != null && range.startsWith("bytes=")) {
                                String[] bounds = range.substring(6).split("-", 2);
                                int start = Integer.parseInt(bounds[0]);
                                int end = Integer.parseInt(bounds[1]);
                                int length = end - start + 1;
                                rangeRequests.incrementAndGet();
                                out.write(("HTTP/1.1 206 Partial Content\r\nAccept-Ranges: bytes\r\nContent-Range: bytes "
                                    + start + "-" + end + "/" + payload.length + "\r\nContent-Length: " + length
                                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                                out.write(payload, start, length);
                            } else {
                                out.write(("HTTP/1.1 200 OK\r\nAccept-Ranges: bytes\r\nContent-Length: " + payload.length
                                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                                out.write(payload);
                            }
                            out.flush();
                        } catch (Exception ignored) {
                        }
                    }, "ycommon-range-worker");
                    worker.setDaemon(true);
                    worker.start();
                } catch (Exception closed) {
                    return;
                }
            }
        }, "ycommon-range-server");
        thread.setDaemon(true);
        thread.start();
        return server;
    }

    @Test public void segmentedRangeDownloadMergesAndVerifiesChecksum() throws Exception {
        byte[] payload = new byte[256 * 1024];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) (i * 17);
        String digest = sha256(payload);
        AtomicInteger rangeRequests = new AtomicInteger();
        ServerSocket server = serveRanges(payload, rangeRequests);
        File directory = Files.createTempDirectory("ycommon-segmented").toFile();
        File destination = new File(directory, "segmented.bin");
        try (YTransferQueue queue = new YTransferQueue(new OkHttpClient(), () -> true, null)) {
            CountDownLatch done = new CountDownLatch(1);
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/segmented.bin",
                destination, "segmented", null, digest, 1, 0, 0, 4, 0, null,
                (task, success) -> done.countDown());
            assertTrue(done.await(10, TimeUnit.SECONDS));
            YTransferQueue.Task task = queue.task(id);
            assertEquals(YTransferQueue.State.COMPLETED, task.state());
            assertEquals(4, task.threadCount());
            assertEquals(payload.length, task.bytes());
            assertEquals(digest, task.sha256());
            assertArrayEquals(payload, Files.readAllBytes(destination.toPath()));
            assertTrue(rangeRequests.get() >= 4);
        } finally {
            server.close();
            destination.delete();
            directory.delete();
        }
    }

    @Test public void speedLimitOptionIsAppliedAndPersistedInJournal() throws Exception {
        byte[] payload = new byte[2048];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) i;
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch seen = new CountDownLatch(1);
        ServerSocket server = serve(payload, 1, null, requests, seen);
        File directory = Files.createTempDirectory("ycommon-speed").toFile();
        File destination = new File(directory, "speed.bin");
        File journal = new File(directory, "queue.tsv");
        String taskId;
        try (YTransferQueue queue = new YTransferQueue(new OkHttpClient(), () -> true, journal)) {
            CountDownLatch done = new CountDownLatch(1);
            long started = System.nanoTime();
            taskId = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/speed.bin",
                destination, "speed", null, "", 1, 0, 0, 1, 2048, null,
                (task, success) -> done.countDown());
            assertTrue(done.await(10, TimeUnit.SECONDS));
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            YTransferQueue.Task task = queue.task(taskId);
            assertEquals(YTransferQueue.State.COMPLETED, task.state());
            assertEquals(1, task.threadCount());
            assertEquals(2048, task.speedLimitBytesPerSecond());
            assertTrue("expected throttled transfer, elapsed=" + elapsedMillis, elapsedMillis >= 700);
            assertArrayEquals(payload, Files.readAllBytes(destination.toPath()));
        }
        YTransferQueue reloaded = new YTransferQueue(new OkHttpClient(), () -> true, journal);
        try {
            YTransferQueue.Task restored = reloaded.task(taskId);
            assertNotNull(restored);
            assertEquals(1, restored.threadCount());
            assertEquals(2048, restored.speedLimitBytesPerSecond());
        } finally {
            reloaded.close();
            server.close();
            destination.delete();
            journal.delete();
            directory.delete();
        }
    }

}
