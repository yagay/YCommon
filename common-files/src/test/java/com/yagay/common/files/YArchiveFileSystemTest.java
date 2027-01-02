package com.yagay.common.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.GZIPOutputStream;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream;
import org.junit.Test;

public class YArchiveFileSystemTest {
    private static final byte[] PAYLOAD = "archive-content".getBytes(StandardCharsets.UTF_8);

    private static void writeTar(File file, java.util.function.Function<OutputStream, OutputStream> compressor) throws Exception {
        try (OutputStream raw = new FileOutputStream(file);
             OutputStream compressed = compressor.apply(raw);
             TarArchiveOutputStream tar = new TarArchiveOutputStream(compressed)) {
            TarArchiveEntry directory = new TarArchiveEntry("docs/");
            tar.putArchiveEntry(directory);
            tar.closeArchiveEntry();
            TarArchiveEntry entry = new TarArchiveEntry("docs/readme.txt");
            entry.setSize(PAYLOAD.length);
            tar.putArchiveEntry(entry);
            tar.write(PAYLOAD);
            tar.closeArchiveEntry();
        }
    }

    private static void assertArchive(File file) throws Exception {
        try (YArchiveFileSystem archive = new YArchiveFileSystem(file)) {
            assertTrue(archive.stat("/docs").directory());
            assertEquals("archive-content", new String(archive.readAll("/docs/readme.txt", 100), StandardCharsets.UTF_8));
            assertEquals(1, archive.list("/docs").size());
            assertThrows(IOException.class, () -> archive.openWrite("/new.txt", false));
            assertThrows(IllegalArgumentException.class, () -> archive.readAll("/../x", 100));
        }
    }

    @Test public void supportsTarAndCompressedTarArchives() throws Exception {
        File dir = Files.createTempDirectory("ycommon-tar").toFile();
        try {
            File tar = new File(dir, "sample.tar");
            writeTar(tar, raw -> raw);
            assertArchive(tar);
            File tgz = new File(dir, "sample.tar.gz");
            writeTar(tgz, raw -> { try { return new GZIPOutputStream(raw); } catch (IOException e) { throw new RuntimeException(e); } });
            assertArchive(tgz);
            File tbz = new File(dir, "sample.tar.bz2");
            writeTar(tbz, raw -> { try { return new BZip2CompressorOutputStream(raw); } catch (IOException e) { throw new RuntimeException(e); } });
            assertArchive(tbz);
            File txz = new File(dir, "sample.tar.xz");
            writeTar(txz, raw -> { try { return new XZCompressorOutputStream(raw); } catch (IOException e) { throw new RuntimeException(e); } });
            assertArchive(txz);
        } finally {
            delete(dir);
        }
    }

    @Test public void supportsSevenZipArchives() throws Exception {
        File dir = Files.createTempDirectory("ycommon-sevenz").toFile();
        try {
            File archiveFile = new File(dir, "sample.7z");
            try (SevenZOutputFile seven = new SevenZOutputFile(archiveFile)) {
                SevenZArchiveEntry directory = new SevenZArchiveEntry();
                directory.setName("docs");
                directory.setDirectory(true);
                seven.putArchiveEntry(directory);
                seven.closeArchiveEntry();
                SevenZArchiveEntry entry = new SevenZArchiveEntry();
                entry.setName("docs/readme.txt");
                entry.setSize(PAYLOAD.length);
                seven.putArchiveEntry(entry);
                seven.write(PAYLOAD);
                seven.closeArchiveEntry();
            }
            assertArchive(archiveFile);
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
