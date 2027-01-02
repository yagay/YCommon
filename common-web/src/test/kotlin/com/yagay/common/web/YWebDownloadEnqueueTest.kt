package com.yagay.common.web

import com.yagay.common.services.YTransferQueue
import com.yagay.common.services.hosted.YHostedTransferQueue
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicReference

class YWebDownloadEnqueueTest {
    private fun serve(payload: ByteArray): ServerSocket {
        val server = ServerSocket(0)
        val thread = Thread {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = socket.getOutputStream()
                    out.write(("HTTP/1.1 200 OK\r\nContent-Length: " + payload.size +
                        "\r\nConnection: close\r\n\r\n").toByteArray(StandardCharsets.US_ASCII))
                    out.write(payload)
                    out.flush()
                }
            } catch (_: Exception) {
            } finally {
                try { server.close() } catch (_: Exception) {}
            }
        }
        thread.isDaemon = true
        thread.start()
        return server
    }

    private fun awaitApp(queue: YTransferQueue, id: String): YTransferQueue.Task {
        val deadline = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < deadline) {
            val task = queue.task(id)
            if (task != null && task.state() != YTransferQueue.State.QUEUED && task.state() != YTransferQueue.State.RUNNING) {
                return task
            }
            Thread.sleep(20)
        }
        throw AssertionError("app transfer did not finish")
    }

    private fun awaitHosted(queue: YHostedTransferQueue, id: String): YHostedTransferQueue.Task {
        val deadline = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < deadline) {
            val task = queue.task(id)
            if (task != null && task.state() != YHostedTransferQueue.State.QUEUED && task.state() != YHostedTransferQueue.State.RUNNING) {
                return task
            }
            Thread.sleep(20)
        }
        throw AssertionError("hosted transfer did not finish")
    }

    @Suppress("UNCHECKED_CAST")
    private fun newHostedQueue(): YHostedTransferQueue {
        val constructor = YHostedTransferQueue::class.java.getDeclaredConstructor(
            OkHttpClient::class.java, java.util.function.BooleanSupplier::class.java, File::class.java)
        constructor.isAccessible = true
        return constructor.newInstance(OkHttpClient(), java.util.function.BooleanSupplier { true }, null) as YHostedTransferQueue
    }

    @Test
    fun appAndHostedOverloadsEnqueueWithoutCrossCast() {
        val directory = Files.createTempDirectory("yc-web-download").toFile()
        val appPayload = "app-download".toByteArray(StandardCharsets.UTF_8)
        val hostedPayload = "hosted-download".toByteArray(StandardCharsets.UTF_8)
        val appServer = serve(appPayload)
        val hostedServer = serve(hostedPayload)
        val appQueue = YTransferQueue(OkHttpClient(), { true }, null)
        val hostedQueue = newHostedQueue()
        try {
            val appDownload = YWebDownload("http://127.0.0.1:${appServer.localPort}/app.txt", "UA",
                "attachment", "text/plain", appPayload.size.toLong(), "app.txt")
            val appId = appDownload.enqueue(appQueue, directory, mapOf("X-Test" to "yes"))
            assertNotNull(appId)
            val appTask = awaitApp(appQueue, appId)
            assertEquals(YTransferQueue.State.COMPLETED, appTask.state())
            assertEquals("app-download", File(directory, "app.txt").readText(StandardCharsets.UTF_8))

            val hostedDownload = YWebDownload("http://127.0.0.1:${hostedServer.localPort}/hosted.txt", "UA",
                "attachment", "text/plain", hostedPayload.size.toLong(), "hosted.txt")
            val hostedId = hostedDownload.enqueue(hostedQueue, directory)
            assertNotNull(hostedId)
            val hostedTask = awaitHosted(hostedQueue, hostedId)
            assertEquals(YHostedTransferQueue.State.COMPLETED, hostedTask.state())
            assertEquals("hosted-download", File(directory, "hosted.txt").readText(StandardCharsets.UTF_8))
        } finally {
            appQueue.close()
            hostedQueue.close()
            appServer.close()
            hostedServer.close()
            directory.deleteRecursively()
        }
    }
}
