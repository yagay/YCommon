package com.yagay.common.services.hosted;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.msfscc.FileAttributes;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.smbj.SMBClient;
import com.hierynomus.smbj.SmbConfig;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.connection.Connection;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.DiskShare;
import com.hierynomus.smbj.share.File;
import com.hierynomus.smbj.share.DiskEntry;
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** SMB2/3 client backed by SMBJ. Runs in the host process with plugin internet permission gating. */
public final class YHostedSmb {
    public record Credentials(String domain, String username, String password) {}
    public record Entry(String name, String path, boolean directory, long bytes) {}

    private final String host;
    private final int port;
    private final Credentials credentials;

    public YHostedSmb(String host, int port, Credentials credentials) {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) throw new IllegalArgumentException("invalid SMB endpoint");
        this.host = host.trim();
        this.port = port;
        this.credentials = credentials == null ? new Credentials("", "guest", "") : credentials;
    }

    private interface Operation<T> { T run(DiskShare share) throws IOException; }

    private synchronized <T> T withShare(String shareName, Operation<T> operation) throws IOException {
        if (shareName == null || shareName.trim().isEmpty()) throw new IOException("SMB share required");
        SmbConfig config = SmbConfig.builder().withTimeout(12, TimeUnit.SECONDS).withSoTimeout(12, TimeUnit.SECONDS).build();
        try (SMBClient client = new SMBClient(config);
             Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(
                credentials.username() == null ? "guest" : credentials.username(),
                credentials.password() == null ? new char[0] : credentials.password().toCharArray(),
                credentials.domain() == null ? "" : credentials.domain());
            Session session = connection.authenticate(auth);
            DiskShare share = (DiskShare) session.connectShare(shareName);
            try { return operation.run(share); }
            finally { try { share.close(); } catch (Exception ignored) {} }
        } catch (IOException error) { throw error; }
        catch (Exception error) { throw new IOException("SMB error: " + error.getClass().getSimpleName(), error); }
    }

    public List<Entry> list(String shareName, String path) throws IOException {
        return withShare(shareName, share -> {
            List<Entry> entries = new ArrayList<>();
            String dir = path == null || path.trim().isEmpty() ? "" : path.replace('\\', '/').replaceAll("^/+|/+$", "");
            for (FileIdBothDirectoryInformation info : share.list(dir)) {
                String name = info.getFileName();
                if (".".equals(name) || "..".equals(name)) continue;
                boolean directory = (info.getFileAttributes() & FileAttributes.FILE_ATTRIBUTE_DIRECTORY.getValue()) != 0;
                String entryPath = dir.isEmpty() ? name : dir + "/" + name;
                entries.add(new Entry(name, entryPath, directory, info.getEndOfFile()));
                if (entries.size() >= 4000) break;
            }
            return entries;
        });
    }

    public byte[] get(String shareName, String path, int maxBytes) throws IOException {
        return withShare(shareName, share -> {
            try (File file = share.openFile(path.replace('/', '\\'),
                    EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN, null);
                 InputStream in = file.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[65536];
                int n, total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > maxBytes) throw new IOException("SMB read exceeds limit");
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        });
    }

    public void put(String shareName, String path, byte[] data) throws IOException {
        withShare(shareName, share -> {
            try (File file = share.openFile(path.replace('/', '\\'),
                    EnumSet.of(AccessMask.GENERIC_WRITE), null, SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OVERWRITE_IF, null)) {
                file.write(data, 0, 0, data.length);
                file.flush();
            }
            return null;
        });
    }

    public void mkdir(String shareName, String path) throws IOException {
        withShare(shareName, share -> { share.mkdir(path.replace('/', '\\')); return null; });
    }

    public void delete(String shareName, String path, boolean recursive) throws IOException {
        withShare(shareName, share -> {
            String nativePath = path.replace('/', '\\');
            boolean directory = share.folderExists(nativePath);
            if (directory) share.rmdir(nativePath, recursive);
            else if (share.fileExists(nativePath)) share.rm(nativePath);
            return null;
        });
    }

    public void rename(String shareName, String from, String to) throws IOException {
        withShare(shareName, share -> {
            try (DiskEntry entry = share.open(from.replace('/', '\\'),
                    EnumSet.of(AccessMask.DELETE), null, SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN, null)) {
                entry.rename(to.replace('/', '\\'), true);
            }
            return null;
        });
    }
}
