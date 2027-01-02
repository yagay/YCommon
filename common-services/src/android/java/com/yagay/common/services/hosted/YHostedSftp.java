package com.yagay.common.services.hosted;

import com.jcraft.jsch.*;
import java.io.*;
import java.util.*;

/** SFTP client backed by JSch, with password or private-key authentication. */
public final class YHostedSftp {
    public record Credentials(String username, String password, String privateKeyPath, String passphrase) {}
    public record Entry(String name, String path, boolean directory, long bytes) {}

    private final String host;
    private final int port;
    private final Credentials credentials;

    public YHostedSftp(String host, int port, Credentials credentials) {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) throw new IllegalArgumentException("invalid SFTP endpoint");
        this.host = host.trim();
        this.port = port;
        this.credentials = credentials == null ? new Credentials("root", "", null, null) : credentials;
    }

    private interface Operation<T> { T run(ChannelSftp channel) throws Exception; }

    private synchronized <T> T withChannel(Operation<T> operation) throws IOException {
        Session session = null;
        ChannelSftp channel = null;
        try {
            JSch jsch = new JSch();
            String key = credentials.privateKeyPath();
            if (key != null && !key.trim().isEmpty()) {
                if (credentials.passphrase() != null && !credentials.passphrase().isEmpty())
                    jsch.addIdentity(key, credentials.passphrase());
                else jsch.addIdentity(key);
            }
            String user = credentials.username() == null || credentials.username().trim().isEmpty() ? "root" : credentials.username();
            session = jsch.getSession(user, host, port);
            if (credentials.password() != null && !credentials.password().isEmpty()) session.setPassword(credentials.password());
            session.setConfig("StrictHostKeyChecking", "no");
            session.setConfig("PreferredAuthentications", "publickey,password,keyboard-interactive");
            session.setTimeout(12_000);
            session.connect(12_000);
            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(12_000);
            try { return operation.run(channel); }
            finally { try { channel.disconnect(); } catch (Exception ignored) {} try { session.disconnect(); } catch (Exception ignored) {} }
        } catch (IOException error) { throw error; }
        catch (Exception error) { throw new IOException("SFTP error: " + error.getClass().getSimpleName(), error); }
    }

    public List<Entry> list(String path) throws IOException {
        return withChannel(channel -> {
            List<Entry> entries = new ArrayList<>();
            String dir = path == null || path.trim().isEmpty() ? "." : path;
            Vector<?> vector = channel.ls(dir);
            for (Object raw : vector) {
                if (!(raw instanceof ChannelSftp.LsEntry entry)) continue;
                String name = entry.getFilename();
                if (".".equals(name) || "..".equals(name)) continue;
                SftpATTRS attrs = entry.getAttrs();
                boolean directory = attrs.isDir();
                String entryPath = (dir.equals(".") ? "" : dir.replaceAll("/+$", "")) + "/" + name;
                entries.add(new Entry(name, entryPath, directory, attrs.getSize()));
                if (entries.size() >= 4000) break;
            }
            return entries;
        });
    }

    public byte[] get(String path, int maxBytes) throws IOException {
        return withChannel(channel -> {
            try (InputStream in = channel.get(path); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[65536];
                int n, total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > maxBytes) throw new IOException("SFTP read exceeds limit");
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        });
    }

    public void put(String path, byte[] data) throws IOException {
        withChannel(channel -> {
            try (OutputStream out = channel.put(path)) { out.write(data); }
            return null;
        });
    }

    public void mkdir(String path) throws IOException {
        withChannel(channel -> { channel.mkdir(path); return null; });
    }

    public void delete(String path) throws IOException {
        withChannel(channel -> {
            try { channel.rm(path); }
            catch (SftpException notFile) { channel.rmdir(path); }
            return null;
        });
    }

    public void rename(String from, String to) throws IOException {
        withChannel(channel -> { channel.rename(from, to); return null; });
    }
}
