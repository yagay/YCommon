package com.yagay.common.files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

public class YFileSystemsTest {
    @Test public void pathValidationRejectsTraversalAndPreservesSchemes() {
        assertEquals("/a/b", YFilePath.parse("file:///a/b").path());
        assertEquals("content", YFilePath.parse("content://authority/tree/x").scheme());
        assertThrows(IllegalArgumentException.class, () -> YFilePath.parse("/a/../b"));
        assertThrows(IllegalArgumentException.class, () -> YFilePath.parse("/a/%2e%2e/b"));
        assertThrows(IllegalArgumentException.class, () -> YFilePath.parse("relative/path"));
        assertEquals("/a/b/c", YFilePath.parse("/a/b").resolve("c").path());
        assertEquals("/a", YFilePath.parse("/a/b").parentPath());
    }

    @Test public void localFileSystemSupportsCrudAndRootConfinement() throws Exception {
        File root = Files.createTempDirectory("ycommon-files").toFile();
        try {
            YLocalFileSystem local = new YLocalFileSystem(Collections.singletonList(root));
            String base = "file://" + root.getAbsolutePath().replace('\\', '/');
            local.mkdirs("/sub");
            local.writeAll("/sub/hello.txt", "hello".getBytes(StandardCharsets.UTF_8));
            assertTrue(local.exists("/sub/hello.txt"));
            assertEquals("hello", new String(local.readAll("/sub/hello.txt", 100), StandardCharsets.UTF_8));
            assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8), local.readAll("/sub/hello.txt", 100));
            assertEquals(5, local.stat("/sub/hello.txt").size());
            assertTrue(local.list("/").stream().anyMatch(entry -> entry.name().equals("sub")));
            assertTrue(local.rename("/sub/hello.txt", "renamed.txt"));
            assertFalse(local.exists("/sub/hello.txt"));
            assertTrue(local.exists("/sub/renamed.txt"));
            assertThrows(IOException.class, () -> local.openWrite("/sub/missing/x.txt", false));
            assertThrows(IOException.class, () -> local.stat("/etc/passwd"));
            assertThrows(SecurityException.class, () -> local.stat(new File(root.getParentFile(), "outside.txt").toURI().toString()));
            assertTrue(local.delete("/sub", true));
            assertFalse(local.exists("/sub"));
            assertThrows(IOException.class, () -> YFileSystems.readAll("unknown://x", 1));
        } finally {
            delete(root);
        }
    }

    @Test public void confinedPathsHaveAnExplicitNamespace() throws Exception {
        File base = Files.createTempDirectory("yc-roots").toFile();
        try {
            File first = new File(base, "first"), second = new File(base, "second");
            assertTrue(first.mkdir()); assertTrue(second.mkdir());
            File outside = new File(base, "outside.txt");
            Files.write(outside.toPath(), new byte[]{7});
            YLocalFileSystem single = new YLocalFileSystem(Collections.singletonList(first));
            assertEquals(first.getCanonicalFile(), single.resolve("/"));
            assertEquals(new File(first, outside.getAbsolutePath().substring(1)).getCanonicalFile(),
                single.resolve(outside.getAbsolutePath()));
            assertThrows(SecurityException.class, () -> single.stat(outside.toURI().toString()));
            assertThrows(SecurityException.class, () -> single.rename("/", "escaped"));
            assertTrue(first.isDirectory());
            YLocalFileSystem multiple = new YLocalFileSystem(java.util.Arrays.asList(first, second));
            assertEquals(second.getCanonicalFile(), multiple.resolve(second.getAbsolutePath()));
            assertThrows(SecurityException.class, () -> multiple.stat(outside.getAbsolutePath()));
        } finally { delete(base); }
    }

    @Test public void archiveIsReadOnlyAndListsEntries() throws Exception {
        File dir = Files.createTempDirectory("ycommon-archive").toFile();
        File zip = new File(dir, "sample.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("docs/"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("docs/readme.txt"));
            out.write("zip-content".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        try (YArchiveFileSystem archive = new YArchiveFileSystem(zip)) {
            assertTrue(archive.stat("/docs").directory());
            assertEquals("zip-content", new String(archive.readAll("/docs/readme.txt", 100), StandardCharsets.UTF_8));
            assertEquals(1, archive.list("/docs").size());
            assertThrows(IOException.class, () -> archive.openWrite("/new.txt", false));
            assertThrows(IOException.class, () -> archive.delete("/docs/readme.txt", false));
            assertThrows(IllegalArgumentException.class, () -> archive.readAll("/../x", 100));
        }
        delete(dir);
    }

    @Test public void migrationSupportsDryRunConflictAndDeleteSource() throws Exception {
        File src = Files.createTempDirectory("ycommon-src").toFile();
        File dst = Files.createTempDirectory("ycommon-dst").toFile();
        try {
            YLocalFileSystem source = new YLocalFileSystem(Collections.singletonList(src));
            YLocalFileSystem target = new YLocalFileSystem(Collections.singletonList(dst));
            source.mkdirs("/folder");
            source.writeAll("/folder/a.txt", "alpha".getBytes(StandardCharsets.UTF_8));
            source.writeAll("/folder/b.txt", "beta".getBytes(StandardCharsets.UTF_8));
            YStorageMigration.Options dry = new YStorageMigration.Options(true, false,
                YStorageMigration.ConflictPolicy.OVERWRITE, 100, 1000);
            YStorageMigration.Report dryReport = YStorageMigration.migrate(source, "/", target, "/", dry, null);
            assertEquals(2, dryReport.copied());
            assertEquals(9, dryReport.bytes());
            assertFalse(target.exists("/folder/a.txt"));
            YStorageMigration.Options copy = new YStorageMigration.Options(false, false,
                YStorageMigration.ConflictPolicy.SKIP, 100, 1000);
            YStorageMigration.Report report = YStorageMigration.migrate(source, "/", target, "/", copy, null);
            assertEquals(2, report.copied());
            assertEquals(9, report.bytes());
            assertEquals("alpha", new String(target.readAll("/folder/a.txt", 100), StandardCharsets.UTF_8));
            target.writeAll("/folder/a.txt", "changed".getBytes(StandardCharsets.UTF_8));
            target.delete("/folder/b.txt", false);
            YStorageMigration.Report skip = YStorageMigration.migrate(source, "/", target, "/", copy, null);
            assertEquals(1, skip.copied());
            assertEquals(1, skip.skipped());
            assertEquals(1, skip.conflicts());
            assertEquals("changed", new String(target.readAll("/folder/a.txt", 100), StandardCharsets.UTF_8));
            YStorageMigration.Options failing = new YStorageMigration.Options(false, false,
                YStorageMigration.ConflictPolicy.FAIL, 100, 1000);
            assertThrows(IOException.class, () -> YStorageMigration.migrate(source, "/", target, "/", failing, null));
            YStorageMigration.Options move = new YStorageMigration.Options(false, true,
                YStorageMigration.ConflictPolicy.OVERWRITE, 100, 1000);
            YStorageMigration.Report moved = YStorageMigration.migrate(source, "/", target, "/", move, null);
            assertEquals(2, moved.copied());
            assertFalse(source.exists("/folder/a.txt"));
            assertFalse(source.exists("/folder/b.txt"));
        } finally {
            delete(src);
            delete(dst);
        }
    }

    @Test public void recursiveDeleteDoesNotFollowEscapingSymlink() throws Exception {
        File root = Files.createTempDirectory("ycommon-link-root").toFile();
        File outside = Files.createTempDirectory("ycommon-link-outside").toFile();
        File victim = new File(outside, "victim.txt");
        Files.write(victim.toPath(), "keep".getBytes(StandardCharsets.UTF_8));
        File link = new File(root, "escape");
        try {
            Files.createSymbolicLink(link.toPath(), outside.toPath());
        } catch (UnsupportedOperationException | IOException | SecurityException unsupported) {
            delete(root);
            delete(outside);
            return;
        }
        try {
            YLocalFileSystem local = new YLocalFileSystem(Collections.singletonList(root));
            local.writeAll("/inside.txt", "inside".getBytes(StandardCharsets.UTF_8));
            assertFalse(local.list("/").stream().anyMatch(entry -> entry.name().equals("escape")));
            assertThrows(SecurityException.class, () -> local.stat("/escape"));
            assertTrue(local.delete("/", true));
            assertTrue(victim.isFile());
            assertEquals("keep", new String(Files.readAllBytes(victim.toPath()), StandardCharsets.UTF_8));
            assertFalse(link.exists());
        } finally {
            delete(root);
            delete(outside);
        }
    }

    @Test public void failedMigrationPreservesExistingTargetAndRemovesStagingFile() throws Exception {
        File src = Files.createTempDirectory("ycommon-migrate-src").toFile();
        File dst = Files.createTempDirectory("ycommon-migrate-dst").toFile();
        try {
            YLocalFileSystem source = new YLocalFileSystem(Collections.singletonList(src));
            source.writeAll("/existing.txt", "new-content".getBytes(StandardCharsets.UTF_8));
            final YLocalFileSystem targetLocal = new YLocalFileSystem(Collections.singletonList(dst));
            targetLocal.writeAll("/existing.txt", "original".getBytes(StandardCharsets.UTF_8));
            YFileSystem failingTarget = new YFileSystem() {
                @Override public String scheme() { return "file"; }
                @Override public YFileEntry stat(String path) throws IOException { return targetLocal.stat(path); }
                @Override public List<YFileEntry> list(String path) throws IOException { return targetLocal.list(path); }
                @Override public InputStream openRead(String path) throws IOException { return targetLocal.openRead(path); }
                @Override public OutputStream openWrite(String path, boolean append) throws IOException {
                    if (path.contains(".ycommon-part-")) {
                        return new OutputStream() {
                            @Override public void write(int b) throws IOException { throw new IOException("disk full"); }
                            @Override public void write(byte[] b, int off, int len) throws IOException { throw new IOException("disk full"); }
                        };
                    }
                    return targetLocal.openWrite(path, append);
                }
                @Override public boolean delete(String path, boolean recursive) throws IOException { return targetLocal.delete(path, recursive); }
                @Override public boolean mkdirs(String path) throws IOException { return targetLocal.mkdirs(path); }
                @Override public boolean rename(String path, String newName) throws IOException { return targetLocal.rename(path, newName); }
            };
            YStorageMigration.Options options = new YStorageMigration.Options(false, false,
                YStorageMigration.ConflictPolicy.OVERWRITE, 100, 1024);
            assertThrows(IOException.class, () -> YStorageMigration.migrate(source, "/", failingTarget, "/", options, null));
            assertEquals("original", new String(targetLocal.readAll("/existing.txt", 100), StandardCharsets.UTF_8));
            assertFalse(targetLocal.list("/").stream().anyMatch(entry -> entry.name().contains(".ycommon-part-")));
        } finally {
            delete(src);
            delete(dst);
        }
    }

    private static void delete(File file) {
        if (file == null) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }
}
