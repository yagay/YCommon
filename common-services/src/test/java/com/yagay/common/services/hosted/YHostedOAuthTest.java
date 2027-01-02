package com.yagay.common.services.hosted;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import okhttp3.OkHttpClient;
import org.junit.Test;

public class YHostedOAuthTest {
    @Test public void oversizedTokenResponseFailsClosed() throws Exception {
        ServerSocket server = new ServerSocket(0);
        Thread thread = new Thread(() -> {
            try (java.net.Socket socket = server.accept()) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                while (true) {
                    String line = reader.readLine();
                    if (line == null || line.isEmpty()) break;
                }
                byte[] body = new byte[300_000];
                java.util.Arrays.fill(body, (byte) 'x');
                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().write(body);
                socket.getOutputStream().flush();
            } catch (Exception ignored) {
            } finally {
                try { server.close(); } catch (Exception ignored) {}
            }
        });
        thread.setDaemon(true);
        thread.start();
        try {
            IOException failure = assertThrows(IOException.class, () ->
                YHostedOAuth.exchangeCode(new OkHttpClient(), "http://127.0.0.1:" + server.getLocalPort() + "/token",
                    "client", "code", "https://app.example/callback", "verifier", null));
            assertTrue(failure.getMessage().contains("too large"));
        } finally {
            server.close();
        }
    }
}
