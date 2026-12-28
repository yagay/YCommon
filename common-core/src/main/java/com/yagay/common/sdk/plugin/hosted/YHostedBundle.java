package com.yagay.common.sdk.plugin.hosted;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Signed, bounded executable package. No Android or Xposed API in the wire verifier. */
public final class YHostedBundle {
    private YHostedBundle() {}
    public static final int MAX_DEX = 32 * 1024 * 1024;
    public static final int MAX_ARCHIVE = MAX_DEX + 1024 * 1024;
    public record Verified(byte[] manifest, byte[] dex) {
        public Verified { manifest = manifest.clone(); dex = dex.clone(); }
        @Override public byte[] manifest(){ return manifest.clone(); }
        @Override public byte[] dex(){ return dex.clone(); }
    }
    public static byte[] signatureInput(byte[] manifest, byte[] dex) throws GeneralSecurityException, IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(out);
        data.write("YPLUGIN-1\0".getBytes(StandardCharsets.US_ASCII));
        data.writeInt(manifest.length); data.write(manifest);
        data.writeInt(dex.length); data.write(MessageDigest.getInstance("SHA-256").digest(dex));
        data.flush(); return out.toByteArray();
    }
    public static Verified verify(File archive, Collection<PublicKey> keys) throws IOException, GeneralSecurityException {
        if (!archive.isFile() || archive.length() > MAX_ARCHIVE || keys.isEmpty()) throw new IOException("archive or trust unavailable");
        Map<String,byte[]> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry())!=null) {
                String name=entry.getName();
                int max=switch(name) { case "manifest.json" -> 65536; case "classes.dex" -> MAX_DEX; case "signature.sig" -> 2048; default -> 0; };
                if (max==0 || entry.isDirectory() || files.containsKey(name)) throw new IOException("unexpected archive entry");
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192]; int n, total=0;
                while ((n=zip.read(buffer))!=-1) { if ((total+=n)>max) throw new IOException("entry too large"); out.write(buffer,0,n); }
                files.put(name,out.toByteArray());
            }
        }
        byte[] manifest=files.get("manifest.json"), dex=files.get("classes.dex"), sig=files.get("signature.sig");
        if (manifest==null || manifest.length==0 || dex==null || dex.length<8 || sig==null || sig.length==0 ||
            dex[0]!='d'||dex[1]!='e'||dex[2]!='x'||dex[3]!='\n') throw new IOException("missing plugin payload");
        byte[] signed=signatureInput(manifest,dex);
        for (PublicKey key:keys) {
            String algorithm=switch(key.getAlgorithm()) { case "RSA" -> "SHA256withRSA"; case "EC" -> "SHA256withECDSA"; default -> null; };
            if(algorithm==null) continue;
            try {
                Signature verifier=Signature.getInstance(algorithm);
                verifier.initVerify(key); verifier.update(signed);
                if(verifier.verify(sig)) return new Verified(manifest,dex);
            } catch (GeneralSecurityException ignored) { /* try remaining explicitly trusted keys */ }
        }
        throw new SignatureException("untrusted plugin");
    }
}
