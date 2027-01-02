package com.yagay.common.services.hosted;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Minimal passive-mode FTP/FTPS client with bounded listing and transfers. */
public final class YHostedFtp {
    public record Credentials(String username, String password) {}
    public record Entry(String name, String path, boolean directory, long bytes) {}

    private final String host;
    private final int port;
    private final Credentials credentials;
    private final boolean explicitTls;

    public YHostedFtp(String host, int port, Credentials credentials, boolean explicitTls) {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) throw new IllegalArgumentException("invalid FTP endpoint");
        this.host = host.trim();
        this.port = port;
        this.credentials = credentials == null ? new Credentials("anonymous", "") : credentials;
        this.explicitTls = explicitTls;
    }

    private final class Session implements Closeable {
        Socket control;
        BufferedReader reader;
        BufferedWriter writer;
        Session() throws IOException {
            Socket socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), 10_000);
            socket.setSoTimeout(15_000);
            control = socket;
            setStreams(socket);
            expect(220);
            if (explicitTls) {
                command("AUTH TLS");
                expect(234);
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(control, host, port, true);
                tls.startHandshake();
                setStreams(tls);
                commandExpect("PBSZ 0", 200);
                commandExpect("PROT P", 200);
            }
            String user = credentials.username() == null ? "anonymous" : credentials.username();
            String pass = credentials.password() == null ? "" : credentials.password();
            if (commandExpect("USER " + user, 331)) {
                commandExpect("PASS " + pass, 230);
            } else if (!lastCode.equals("230")) {
                throw new IOException("FTP login failed: " + lastCode);
            }
            commandExpect("TYPE I", 200);
        }
        void setStreams(Socket socket) throws IOException {
            control = socket;
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        }
        String lastCode = "";
        private String readReply() throws IOException {
            String line;
            String code = "";
            StringBuilder out = new StringBuilder();
            while ((line = reader.readLine()) != null) {
                out.append(line).append('\n');
                if (line.length() >= 3) code = line.substring(0, 3);
                if (line.length() < 4 || line.charAt(3) != '-') break;
            }
            lastCode = code;
            return out.toString();
        }
        void expect(int wanted) throws IOException {
            String reply = readReply();
            if (!String.valueOf(wanted).equals(lastCode)) throw new IOException("FTP reply " + lastCode + " expected " + wanted);
        }
        boolean commandExpect(String command, int wanted) throws IOException {
            command(command);
            readReply();
            return String.valueOf(wanted).equals(lastCode);
        }
        void command(String command) throws IOException {
            writer.write(command);
            writer.write("\r\n");
            writer.flush();
        }
        String commandReply(String command) throws IOException {
            command(command);
            return readReply();
        }
        Socket openData() throws IOException {
            String reply = commandReply("EPSV");
            if (!reply.startsWith("229")) {
                reply = commandReply("PASV");
                if (!reply.startsWith("227")) throw new IOException("FTP passive mode failed: " + lastCode);
                int open = reply.indexOf('('), close = reply.indexOf(')');
                if (open < 0 || close < open) throw new IOException("FTP PASV parse failed");
                String[] parts = reply.substring(open + 1, close).split(",");
                if (parts.length < 6) throw new IOException("FTP PASV parse failed");
                String dataHost = parts[0].trim() + "." + parts[1].trim() + "." + parts[2].trim() + "." + parts[3].trim();
                int dataPort = Integer.parseInt(parts[4].trim()) * 256 + Integer.parseInt(parts[5].trim());
                Socket data = new Socket();
                data.connect(new InetSocketAddress(dataHost, dataPort), 10_000);
                return secureData(data, dataHost, dataPort);
            }
            int start = reply.indexOf("(|||"), end = reply.indexOf('|', start + 4);
            if (start < 0 || end < 0) throw new IOException("FTP EPSV parse failed");
            int dataPort = Integer.parseInt(reply.substring(start + 4, end));
            Socket data = new Socket();
            data.connect(new InetSocketAddress(host, dataPort), 10_000);
            return secureData(data, host, dataPort);
        }
        private Socket secureData(Socket data, String peerHost, int peerPort) throws IOException {
            Socket result = data;
            if (explicitTls) {
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(data, peerHost, peerPort, true);
                tls.startHandshake();
                result = tls;
            }
            result.setSoTimeout(15_000);
            return result;
        }
        @Override public void close() {
            try { command("QUIT"); } catch (Exception ignored) {}
            try { control.close(); } catch (Exception ignored) {}
        }
    }

    private interface Operation<T> { T run(Session session) throws IOException; }

    private synchronized <T> T withSession(Operation<T> operation) throws IOException {
        try (Session session = new Session()) { return operation.run(session); }
    }

    public List<Entry> list(String path) throws IOException {
        return withSession(session -> {
            Socket data = session.openData();
            session.command("LIST " + (path == null || path.trim().isEmpty() ? "" : path));
            List<Entry> entries = new ArrayList<>();
            try (Socket d = data; BufferedReader in = new BufferedReader(new InputStreamReader(d.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null && entries.size() < 4000) {
                    if (line.trim().isEmpty()) continue;
                    boolean directory = line.startsWith("d");
                    String[] parts = line.trim().split("\\s+", 9);
                    if (parts.length < 9) continue;
                    long bytes = 0;
                    try { bytes = Long.parseLong(parts[4]); } catch (NumberFormatException ignored) {}
                    String name = parts[8];
                    if (name.equals(".") || name.equals("..")) continue;
                    String entryPath = (path == null || path.trim().isEmpty() ? "" : path.replaceAll("/+$", "") + "/") + name;
                    entries.add(new Entry(name, entryPath, directory, bytes));
                }
            }
            session.readReply();
            return entries;
        });
    }

    public byte[] get(String path, int maxBytes) throws IOException {
        return withSession(session -> {
            Socket data = session.openData();
            session.command("RETR " + path);
            try (Socket d = data; InputStream in = d.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[65536];
                int n, total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > maxBytes) throw new IOException("FTP download exceeds limit");
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            } finally {
                session.readReply();
            }
        });
    }

    public void put(String path, byte[] data) throws IOException {
        withSession(session -> {
            Socket socket = session.openData();
            session.command("STOR " + path);
            try (Socket d = socket; OutputStream out = d.getOutputStream()) { out.write(data); }
            session.readReply();
            return null;
        });
    }

    public void mkdir(String path) throws IOException {
        withSession(session -> {
            if (!session.commandExpect("MKD " + path, 257)) throw new IOException("FTP MKD failed: " + session.lastCode);
            return null;
        });
    }

    public void delete(String path) throws IOException {
        withSession(session -> {
            if (!session.commandExpect("DELE " + path, 250) && !session.commandExpect("RMD " + path, 250)) throw new IOException("FTP delete failed: " + session.lastCode);
            return null;
        });
    }

    public void rename(String from, String to) throws IOException {
        withSession(session -> {
            if (!session.commandExpect("RNFR " + from, 350)) throw new IOException("FTP RNFR failed: " + session.lastCode);
            if (!session.commandExpect("RNTO " + to, 250)) throw new IOException("FTP RNTO failed: " + session.lastCode);
            return null;
        });
    }
}
