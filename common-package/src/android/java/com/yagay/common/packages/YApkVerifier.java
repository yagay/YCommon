package com.yagay.common.packages;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bounded APK integrity verifier: file SHA-256, package/version metadata and signer certificate
 * digest. It never installs or trusts an unsigned/unreadable archive and fails closed. */
public final class YApkVerifier {
    public record Expected(String packageName, long versionCode, String fileSha256, String signerSha256) {
        public Expected {
            if (!YAppCatalog.validPackageName(packageName)) throw new IllegalArgumentException("package name");
            if (versionCode < -1) throw new IllegalArgumentException("version code");
            if (fileSha256 != null && !fileSha256.isEmpty() && !fileSha256.matches("[0-9a-fA-F]{64}"))
                throw new IllegalArgumentException("file sha256");
            if (signerSha256 == null || !signerSha256.matches("[0-9a-fA-F]{64}"))
                throw new IllegalArgumentException("signer sha256");
        }
    }

    public record Result(boolean valid, String reason, String packageName, long versionCode,
                         String fileSha256, String signerSha256) {}

    private YApkVerifier() {}

    @SuppressWarnings("deprecation")
    public static Result verify(Context context, File apk, Expected expected) {
        if (context == null || apk == null || expected == null) throw new IllegalArgumentException("arguments");
        if (!apk.isFile() || apk.length() <= 0 || apk.length() > 2L * 1024 * 1024 * 1024)
            return new Result(false, "invalid_apk", "", -1, "", "");
        String fileDigest;
        try { fileDigest = digestFile(apk); }
        catch (IOException unreadable) { return new Result(false, "unreadable_apk", "", -1, "", ""); }
        if (expected.fileSha256() != null && !expected.fileSha256().isEmpty()
            && !equalHex(expected.fileSha256(), fileDigest))
            return new Result(false, "file_checksum", "", -1, fileDigest, "");
        PackageInfo info;
        try {
            info = context.getApplicationContext().getPackageManager()
                .getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (RuntimeException unavailable) {
            return new Result(false, "archive_unreadable", "", -1, fileDigest, "");
        }
        if (info == null || info.packageName == null)
            return new Result(false, "archive_invalid", "", -1, fileDigest, "");
        long versionCode = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        if (!expected.packageName().equals(info.packageName))
            return new Result(false, "package_mismatch", info.packageName, versionCode, fileDigest, "");
        if (expected.versionCode() >= 0 && expected.versionCode() != versionCode)
            return new Result(false, "version_mismatch", info.packageName, versionCode, fileDigest, "");
        SigningInfo signing = info.signingInfo;
        if (signing == null) return new Result(false, "unsigned", info.packageName, versionCode, fileDigest, "");
        Signature[] signers;
        try { signers = signing.getApkContentsSigners(); }
        catch (RuntimeException unavailable) { return new Result(false, "signature_unreadable", info.packageName, versionCode, fileDigest, ""); }
        if (signers == null || signers.length != 1)
            return new Result(false, signers == null || signers.length == 0 ? "unsigned" : "multiple_signers",
                info.packageName, versionCode, fileDigest, "");
        String signerDigest;
        try { signerDigest = digestBytes(signers[0].toByteArray()); }
        catch (NoSuchAlgorithmException unavailable) { return new Result(false, "digest_unavailable", info.packageName, versionCode, fileDigest, ""); }
        if (!equalHex(expected.signerSha256(), signerDigest))
            return new Result(false, "signer_mismatch", info.packageName, versionCode, fileDigest, signerDigest);
        return new Result(true, "", info.packageName, versionCode, fileDigest, signerDigest);
    }

    public static String digestFile(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(file)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("SHA-256 unavailable", unavailable);
        }
    }

    static String digestBytes(byte[] data) throws NoSuchAlgorithmException {
        return hex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.US, "%02x", b & 0xff));
        return out.toString();
    }

    private static boolean equalHex(String expected, String actual) {
        return MessageDigest.isEqual(expected.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
            actual.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }
}
