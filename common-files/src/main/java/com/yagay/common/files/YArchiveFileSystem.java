package com.yagay.common.files;

import com.github.junrar.Archive;
import com.github.junrar.exception.RarException;
import com.github.junrar.rarfile.FileHeader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

/** Read-only archive view over any backing YFileSystem (local, SAF, root or remote).
 * Supports ZIP, TAR, TAR.GZ/TGZ, TAR.BZ2, TAR.XZ, 7z and RAR. Entry names are normalized;
 * absolute paths and traversal entries are rejected. Non-streaming formats are staged to a
 * bounded private temp file only when the backing is not already a local file. */
public final class YArchiveFileSystem implements YFileSystem {
    private static final int MAX_ENTRIES = 20_000;
    private static final long DEFAULT_MAX_ENTRY_BYTES = 64L * 1024 * 1024;
    private static final long MAX_STAGED_ARCHIVE_BYTES = 512L * 1024 * 1024;
    private final YFileSystem backing;
    private final String archivePath;
    private final long maxEntryBytes;
    private final File localFile;

    private enum Format { ZIP, TAR, TAR_GZ, TAR_BZ2, TAR_XZ, SEVEN_Z, RAR }

    public YArchiveFileSystem(File archive) {
        if (archive == null) throw new IllegalArgumentException("archive");
        this.backing = new YLocalFileSystem();
        this.archivePath = archive.getAbsolutePath();
        this.maxEntryBytes = DEFAULT_MAX_ENTRY_BYTES;
        this.localFile = archive;
    }

    public YArchiveFileSystem(YFileSystem backing, String archivePath) {
        this(backing, archivePath, DEFAULT_MAX_ENTRY_BYTES, null);
    }

    public YArchiveFileSystem(YFileSystem backing, String archivePath, long maxEntryBytes) {
        this(backing, archivePath, maxEntryBytes, null);
    }

    private YArchiveFileSystem(YFileSystem backing, String archivePath, long maxEntryBytes, File localFile) {
        if (backing == null) throw new IllegalArgumentException("backing");
        if (archivePath == null || archivePath.trim().isEmpty()) throw new IllegalArgumentException("archive path");
        if (maxEntryBytes < 1 || maxEntryBytes > 512L * 1024 * 1024) throw new IllegalArgumentException("entry limit");
        this.backing = backing;
        this.archivePath = archivePath;
        this.maxEntryBytes = maxEntryBytes;
        this.localFile = localFile;
    }

    @Override public String scheme() { return "archive"; }

    private static String normalizeEntry(String raw) throws IOException {
        if (raw == null) throw new IllegalArgumentException("entry");
        String value = raw.replace('\\', '/');
        if (value.startsWith("/") || value.indexOf('\0') >= 0) throw new IOException("unsafe archive entry");
        StringBuilder out = new StringBuilder();
        for (String segment : value.split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) continue;
            if ("..".equals(segment)) throw new IOException("unsafe archive entry");
            if (out.length() > 0) out.append('/');
            out.append(segment);
        }
        return out.toString();
    }

    private static String baseName(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String key(String path) {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return "";
        return normalized.substring(1);
    }

    private static long safeTime(Date date) {
        return date == null ? 0L : Math.max(0L, date.getTime());
    }

    private byte[] readMagic() throws IOException {
        byte[] buffer = new byte[512];
        try (InputStream input = backing.openRead(archivePath)) {
            int total = 0;
            while (total < buffer.length) {
                int read = input.read(buffer, total, buffer.length - total);
                if (read < 0) break;
                total += read;
            }
            return Arrays.copyOf(buffer, total);
        }
    }

    private Format detectFormat() throws IOException {
        byte[] magic = readMagic();
        if (magic.length >= 4 && magic[0] == 'P' && magic[1] == 'K'
            && ((magic[2] == 3 && magic[3] == 4) || (magic[2] == 5 && magic[3] == 6)
                || (magic[2] == 7 && magic[3] == 8))) return Format.ZIP;
        if (SevenZFile.matches(magic, magic.length)) return Format.SEVEN_Z;
        if (magic.length >= 7 && magic[0] == 'R' && magic[1] == 'a' && magic[2] == 'r'
            && magic[3] == '!' && magic[4] == 0x1A && magic[5] == 0x07) return Format.RAR;
        if (magic.length >= 2 && (magic[0] & 0xff) == 0x1f && (magic[1] & 0xff) == 0x8b)
            return Format.TAR_GZ;
        if (magic.length >= 3 && magic[0] == 'B' && magic[1] == 'Z' && magic[2] == 'h')
            return Format.TAR_BZ2;
        if (magic.length >= 6 && (magic[0] & 0xff) == 0xfd && magic[1] == '7' && magic[2] == 'z'
            && magic[3] == 'X' && magic[4] == 'Z' && magic[5] == 0) return Format.TAR_XZ;
        if (TarArchiveInputStream.matches(magic, magic.length)) return Format.TAR;
        String lower = archivePath.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".7z")) return Format.SEVEN_Z;
        if (lower.endsWith(".rar")) return Format.RAR;
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return Format.TAR_GZ;
        if (lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".tbz"))
            return Format.TAR_BZ2;
        if (lower.endsWith(".tar.xz") || lower.endsWith(".txz")) return Format.TAR_XZ;
        if (lower.endsWith(".tar")) return Format.TAR;
        return Format.ZIP;
    }

    private void addEntry(Map<String, YFileEntry> entries, String rawName, boolean directory,
                          long size, long modified) throws IOException {
        String name = normalizeEntry(rawName);
        if (name.isEmpty()) return;
        if (size > maxEntryBytes) throw new IOException("archive entry size limit");
        entries.put(name, new YFileEntry("/" + name, baseName(name), directory ? -1L : size,
            Math.max(0L, modified), directory,
            directory ? "inode/directory" : "application/octet-stream"));
        int slash = name.indexOf('/');
        while (slash > 0) {
            String parent = name.substring(0, slash);
            entries.putIfAbsent(parent, new YFileEntry("/" + parent, baseName(parent), -1L, 0L,
                true, "inode/directory"));
            slash = name.indexOf('/', slash + 1);
        }
    }

    private Map<String, YFileEntry> scan() throws IOException {
        Map<String, YFileEntry> entries = new LinkedHashMap<>();
        Format format = detectFormat();
        switch (format) {
            case ZIP -> scanZip(entries);
            case TAR, TAR_GZ, TAR_BZ2, TAR_XZ -> scanTar(entries, format);
            case SEVEN_Z -> withArchiveFile(file -> {
                scanSevenZ(entries, file);
                return null;
            });
            case RAR -> withArchiveFile(file -> {
                scanRar(entries, file);
                return null;
            });
        }
        return entries;
    }

    private void scanZip(Map<String, YFileEntry> entries) throws IOException {
        try (InputStream raw = backing.openRead(archivePath);
             ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            int count = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) throw new IOException("archive entry limit");
                addEntry(entries, entry.getName(), entry.isDirectory(), entry.getSize(), entry.getTime());
            }
        }
    }

    private static InputStream wrapTar(Format format, InputStream raw) throws IOException {
        return switch (format) {
            case TAR -> raw;
            case TAR_GZ -> new GzipCompressorInputStream(raw, true);
            case TAR_BZ2 -> new BZip2CompressorInputStream(raw, true);
            case TAR_XZ -> new XZCompressorInputStream(raw, true);
            default -> throw new IOException("not a tar archive");
        };
    }

    private void scanTar(Map<String, YFileEntry> entries, Format format) throws IOException {
        try (InputStream raw = backing.openRead(archivePath);
             InputStream decoded = wrapTar(format, raw);
             TarArchiveInputStream tar = new TarArchiveInputStream(decoded)) {
            TarArchiveEntry entry;
            int count = 0;
            while ((entry = tar.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) throw new IOException("archive entry limit");
                addEntry(entries, entry.getName(), entry.isDirectory(), entry.getSize(),
                    entry.getModTime() == null ? 0L : entry.getModTime().getTime());
            }
        }
    }

    private void scanSevenZ(Map<String, YFileEntry> entries, File file) throws IOException {
        try (SevenZFile seven = new SevenZFile(file)) {
            int count = 0;
            for (SevenZArchiveEntry entry : seven.getEntries()) {
                if (++count > MAX_ENTRIES) throw new IOException("archive entry limit");
                addEntry(entries, entry.getName(), entry.isDirectory(), entry.getSize(),
                    entry.getHasLastModifiedDate() ? safeTime(entry.getLastModifiedDate()) : 0L);
            }
        }
    }

    private void scanRar(Map<String, YFileEntry> entries, File file) throws IOException {
        try (Archive archive = new Archive(file)) {
            int count = 0;
            for (FileHeader header : archive.getFileHeaders()) {
                if (++count > MAX_ENTRIES) throw new IOException("archive entry limit");
                String name = header.getFileNameString();
                if (name == null || name.isEmpty()) name = header.getFileNameW();
                if (name == null || name.isEmpty()) continue;
                addEntry(entries, name, header.isDirectory(), header.getFullUnpackSize(),
                    safeTime(header.getMTime()));
            }
        } catch (RarException error) {
            throw new IOException("RAR archive invalid", error);
        }
    }

    private byte[] readBounded(InputStream input, long limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > limit) throw new IOException("archive entry size limit");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private byte[] readStreaming(Format format, String key) throws IOException {
        try (InputStream raw = backing.openRead(archivePath)) {
            if (format == Format.ZIP) {
                try (ZipInputStream zip = new ZipInputStream(raw)) {
                    ZipEntry entry;
                    while ((entry = zip.getNextEntry()) != null) {
                        if (!normalizeEntry(entry.getName()).equals(key)) continue;
                        if (entry.isDirectory()) throw new IOException("archive entry is a directory");
                        return readBounded(zip, maxEntryBytes);
                    }
                }
            } else {
                try (InputStream decoded = wrapTar(format, raw);
                     TarArchiveInputStream tar = new TarArchiveInputStream(decoded)) {
                    TarArchiveEntry entry;
                    while ((entry = tar.getNextEntry()) != null) {
                        if (!normalizeEntry(entry.getName()).equals(key)) continue;
                        if (entry.isDirectory()) throw new IOException("archive entry is a directory");
                        return readBounded(tar, maxEntryBytes);
                    }
                }
            }
        }
        throw new IOException("archive entry not found");
    }

    private byte[] readSevenZ(File file, String key) throws IOException {
        try (SevenZFile seven = new SevenZFile(file)) {
            for (SevenZArchiveEntry entry : seven.getEntries()) {
                if (!normalizeEntry(entry.getName()).equals(key)) continue;
                if (entry.isDirectory()) throw new IOException("archive entry is a directory");
                try (InputStream input = seven.getInputStream(entry)) {
                    return readBounded(input, maxEntryBytes);
                }
            }
        }
        throw new IOException("archive entry not found");
    }

    private byte[] readRar(File file, String key) throws IOException {
        try (Archive archive = new Archive(file)) {
            for (FileHeader header : archive.getFileHeaders()) {
                String name = header.getFileNameString();
                if (name == null || name.isEmpty()) name = header.getFileNameW();
                if (name == null || !normalizeEntry(name).equals(key)) continue;
                if (header.isDirectory()) throw new IOException("archive entry is a directory");
                if (header.isEncrypted()) throw new IOException("encrypted archive unsupported");
                if (header.getFullUnpackSize() > maxEntryBytes) throw new IOException("archive entry size limit");
                try (InputStream input = archive.getInputStream(header)) {
                    return readBounded(input, maxEntryBytes);
                }
            }
        } catch (RarException error) {
            throw new IOException("RAR archive invalid", error);
        }
        throw new IOException("archive entry not found");
    }

    private interface ArchiveFileReader<T> {
        T read(File file) throws IOException;
    }

    private <T> T withArchiveFile(ArchiveFileReader<T> reader) throws IOException {
        if (localFile != null) return reader.read(localFile);
        File temp = File.createTempFile("ycommon-archive-", ".tmp");
        try {
            long total = 0;
            try (InputStream input = backing.openRead(archivePath);
                 OutputStream output = new FileOutputStream(temp)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_STAGED_ARCHIVE_BYTES) throw new IOException("archive too large");
                    output.write(buffer, 0, read);
                }
            }
            return reader.read(temp);
        } finally {
            try { temp.delete(); } catch (RuntimeException ignored) {}
        }
    }

    @Override public YFileEntry stat(String path) throws IOException {
        String key = key(path);
        if (key.isEmpty()) return new YFileEntry("/", "", -1, 0, true, "inode/directory");
        YFileEntry entry = scan().get(key);
        if (entry == null) throw new IOException("archive entry not found");
        return entry;
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        String key = key(path);
        Map<String, YFileEntry> entries = scan();
        if (!key.isEmpty()) {
            YFileEntry dir = entries.get(key);
            if (dir == null || !dir.directory()) throw new IOException("not a directory");
        }
        String prefix = key.isEmpty() ? "" : key + "/";
        List<YFileEntry> out = new ArrayList<>();
        for (Map.Entry<String, YFileEntry> item : entries.entrySet()) {
            String name = item.getKey();
            if (!name.startsWith(prefix) || name.equals(key)) continue;
            String rest = name.substring(prefix.length());
            if (rest.isEmpty() || rest.indexOf('/') >= 0) continue;
            out.add(item.getValue());
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed()
            .thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        String key = key(path);
        if (key.isEmpty()) throw new IOException("archive root is a directory");
        Format format = detectFormat();
        byte[] data = switch (format) {
            case ZIP, TAR, TAR_GZ, TAR_BZ2, TAR_XZ -> readStreaming(format, key);
            case SEVEN_Z -> withArchiveFile(file -> readSevenZ(file, key));
            case RAR -> withArchiveFile(file -> readRar(file, key));
        };
        return new ByteArrayInputStream(data);
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        throw new IOException("archive is read-only");
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        throw new IOException("archive is read-only");
    }

    @Override public boolean mkdirs(String path) throws IOException {
        throw new IOException("archive is read-only");
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        throw new IOException("archive is read-only");
    }

    public static YFileProvider provider() {
        return new YFileProvider() {
            @Override public String scheme() { return "archive"; }
            @Override public YFileSystem open(String uri) throws IOException {
                if (uri == null || !uri.startsWith("archive://")) throw new IOException("archive URI required");
                String raw = uri.substring("archive://".length());
                int marker = raw.indexOf("!/");
                String archive = marker >= 0 ? raw.substring(0, marker) : raw;
                if (!archive.startsWith("/")) archive = "/" + archive;
                return new YArchiveFileSystem(new YLocalFileSystem(), archive);
            }
        };
    }
}
