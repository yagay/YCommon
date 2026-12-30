package com.yagay.common.services.hosted;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import org.junit.Test;

public class YHostedTransferQueueTest {
    private static ServerSocket serveOnce(byte[] payload, boolean supportRange, String expectedRange,
                                          CountDownLatch requestSeen) throws Exception {
        ServerSocket server = new ServerSocket(0);
        Thread thread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                String requestLine = reader.readLine();
                String range = null;
                String line;
                while ((line = reader.readLine()) != null && !line.isEmpty()) {
                    if (line.toLowerCase().startsWith("range:")) range = line.substring(6).trim();
                }
                OutputStream out = socket.getOutputStream();
                byte[] body = payload;
                int start = 0;
                if (supportRange && range != null) {
                    start = Integer.parseInt(range.replace("bytes=", "").replace("-", ""));
                    body = java.util.Arrays.copyOfRange(payload, start, payload.length);
                    out.write(("HTTP/1.1 206 Partial Content\r\nContent-Length: " + body.length
                            + "\r\nContent-Range: bytes " + start + "-" + (payload.length - 1) + "/" + payload.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                } else {
                    out.write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                }
                out.write(body);
                out.flush();
                if (expectedRange != null) assertEquals(expectedRange, range);
                requestSeen.countDown();
            } catch (Exception error) {
                requestSeen.countDown();
            } finally {
                try { server.close(); } catch (Exception ignored) {}
            }
        }, "test-http-server");
        thread.setDaemon(true);
        thread.start();
        return server;
    }

    @Test public void downloadsAndCompletes() throws Exception {
        byte[] payload = "hello hosted transfer queue".getBytes(StandardCharsets.UTF_8);
        CountDownLatch requestSeen = new CountDownLatch(1);
        ServerSocket server = serveOnce(payload, false, null, requestSeen);
        File directory = Files.createTempDirectory("ycommon-transfer").toFile();
        File destination = new File(directory, "file.txt");
        YHostedTransferQueue queue = new YHostedTransferQueue();
        try {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<YHostedTransferQueue.State> finalState = new AtomicReference<>();
            queue.setListener(task -> {
                if (task.state() == YHostedTransferQueue.State.COMPLETED || task.state() == YHostedTransferQueue.State.FAILED) {
                    finalState.set(task.state());
                    done.countDown();
                }
            });
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/file.txt", destination, "file");
            assertNotNull(id);
            assertTrue(requestSeen.await(5, TimeUnit.SECONDS));
            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertEquals(YHostedTransferQueue.State.COMPLETED, finalState.get());
            assertArrayEquals(payload, Files.readAllBytes(destination.toPath()));
            assertEquals(payload.length, queue.task(id).bytes());
            assertEquals(100, queue.task(id).progressPercent());
        } finally {
            queue.close();
            server.close();
            destination.delete();
            directory.delete();
        }
    }

    @Test public void gateRevocationBlocksNewTransfers() throws Exception {
        AtomicBoolean allowed = new AtomicBoolean(true);
        File destination = new File(Files.createTempDirectory("ycommon-gate").toFile(), "blocked.bin");
        YHostedTransferQueue queue = new YHostedTransferQueue(new OkHttpClient(), allowed::get, null);
        try {
            allowed.set(false);
            try {
                queue.enqueue("http://127.0.0.1:1/file.bin", destination, "blocked");
                fail("expected gate denial");
            } catch (SecurityException expected) {
                assertTrue(expected.getMessage().contains("Internet"));
            }
        } finally {
            queue.close();
            if (destination.getParentFile() != null) destination.getParentFile().delete();
        }
    }

    @Test public void cancelInterruptsTransferRunsFinishCallbackAndPersistsJournal() throws Exception {
        ServerSocket server = new ServerSocket(0);
        CountDownLatch requestSeen = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread serverThread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                while (true) {
                    String line = reader.readLine();
                    if (line == null || line.isEmpty()) break;
                }
                requestSeen.countDown();
                release.await(5, TimeUnit.SECONDS);
                OutputStream out = socket.getOutputStream();
                out.write(("HTTP/1.1 200 OK\r\nContent-Length: 1000000\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(new byte[1024]);
                out.flush();
            } catch (Exception ignored) {
            }
        }, "slow-http-server");
        serverThread.setDaemon(true);
        serverThread.start();
        File directory = Files.createTempDirectory("ycommon-cancel").toFile();
        File destination = new File(directory, "cancel.bin");
        File journal = new File(directory, "queue.tsv");
        YHostedTransferQueue queue = new YHostedTransferQueue(new OkHttpClient(), () -> true, journal);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Boolean> finishSuccess = new AtomicReference<>();
        AtomicReference<YHostedTransferQueue.State> finishState = new AtomicReference<>();
        try {
            String id = queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/cancel.bin", destination, "cancel", null, (task, success) -> {
                finishSuccess.set(success);
                finishState.set(task.state());
                finished.countDown();
            });
            assertTrue(requestSeen.await(5, TimeUnit.SECONDS));
            assertTrue(queue.cancel(id));
            assertTrue(finished.await(5, TimeUnit.SECONDS));
            assertEquals(Boolean.FALSE, finishSuccess.get());
            assertEquals(YHostedTransferQueue.State.CANCELED, finishState.get());
            assertTrue(journal.isFile());
            queue.close();
            YHostedTransferQueue reloaded = new YHostedTransferQueue(new OkHttpClient(), () -> true, journal);
            try {
                YHostedTransferQueue.Task restored = reloaded.task(id);
                assertNotNull(restored);
                assertEquals(YHostedTransferQueue.State.CANCELED, restored.state());
                assertEquals(destination.getPath(), restored.destination().getPath());
            } finally {
                reloaded.close();
            }
        } finally {
            release.countDown();
            queue.close();
            server.close();
            destination.delete();
            journal.delete();
            directory.delete();
        }
    }

    @Test public void resumesWithRangeHeader() throws Exception {
        byte[] payload = "0123456789abcdefghij".getBytes(StandardCharsets.UTF_8);
        int existing = 8;
        CountDownLatch requestSeen = new CountDownLatch(1);
        ServerSocket server = serveOnce(payload, true, "bytes=" + existing + "-", requestSeen);
        File directory = Files.createTempDirectory("ycommon-resume").toFile();
        File destination = new File(directory, "resume.bin");
        try (FileOutputStream out = new FileOutputStream(destination)) {
            out.write(payload, 0, existing);
        }
        YHostedTransferQueue queue = new YHostedTransferQueue();
        try {
            CountDownLatch done = new CountDownLatch(1);
            queue.setListener(task -> {
                if (task.state() == YHostedTransferQueue.State.COMPLETED || task.state() == YHostedTransferQueue.State.FAILED) done.countDown();
            });
            queue.enqueue("http://127.0.0.1:" + server.getLocalPort() + "/resume.bin", destination, "resume");
            assertTrue(requestSeen.await(5, TimeUnit.SECONDS));
            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertArrayEquals(payload, Files.readAllBytes(destination.toPath()));
        } finally {
            queue.close();
            server.close();
            destination.delete();
            directory.delete();
        }
    }
}
