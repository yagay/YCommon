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
    public static final int MAX_EXTRAS = 48 * 1024 * 1024;
    public static final int MAX_ARCHIVE = MAX_DEX + MAX_EXTRAS + 1024 * 1024;
    public static final int MAX_EXTRA_ENTRY = 32 * 1024 * 1024;
    public static final int MAX_EXTRA_COUNT = 512;
    public record Verified(byte[] manifest, byte[] dex, Map<String,byte[]> extras) {
        public Verified(byte[] manifest,byte[] dex){this(manifest,dex,Collections.emptyMap());}
        public Verified { manifest = manifest.clone(); dex = dex.clone(); extras=copyExtras(extras); }
        @Override public Map<String,byte[]> extras(){return copyExtras(extras);}
        @Override public byte[] manifest(){ return manifest.clone(); }
        @Override public byte[] dex(){ return dex.clone(); }
    }
    /** Path allowlist; all data paths and bytes are included in the V2 signature. */
    public static boolean validExtra(String name){
        if(name==null||name.length()>240)return false;
        if(name.equals("resources.apk"))return true;
        if(name.matches("lib/arm64-v8a/lib[A-Za-z0-9_.-]+\\.so"))return true;
        if(!name.startsWith("assets/"))return false;
        for(String part:name.split("/",-1)){
            if(part.equals(".")||part.equals("..")||!part.matches("[A-Za-z0-9_.-]+"))return false;
        }
        return true;
    }
    private static Map<String,byte[]> checkedExtras(Map<String,byte[]> extras,boolean clone){
        if(extras.size()>MAX_EXTRA_COUNT)throw new IllegalArgumentException("extra count");
        int total=0;Map<String,byte[]> out=new TreeMap<>();
        for(var entry:extras.entrySet()){
            byte[] bytes=entry.getValue();
            if(!validExtra(entry.getKey())||bytes==null||bytes.length>MAX_EXTRA_ENTRY||(total+=bytes.length)>MAX_EXTRAS)
                throw new IllegalArgumentException("extra limit or path");
            out.put(entry.getKey(),clone?bytes.clone():bytes);
        }
        return Collections.unmodifiableMap(out);
    }
    private static Map<String,byte[]> copyExtras(Map<String,byte[]> extras){return checkedExtras(extras,true);}
    public static byte[] signatureInput(byte[] manifest,byte[] dex,Map<String,byte[]> extras)throws GeneralSecurityException,IOException{
        if(extras.isEmpty())return signatureInput(manifest,dex);
        Map<String,byte[]> sorted=checkedExtras(extras,false);
        var out=new ByteArrayOutputStream();var data=new DataOutputStream(out);
        data.write("YPLUGIN-2\0".getBytes(StandardCharsets.US_ASCII));
        byte[] base=signatureInput(manifest,dex);data.writeInt(base.length);data.write(base);
        data.writeInt(sorted.size());
        var digest=MessageDigest.getInstance("SHA-256");
        for(var entry:sorted.entrySet()){
            data.writeUTF(entry.getKey());data.writeInt(entry.getValue().length);data.write(digest.digest(entry.getValue()));
        }
        data.flush();return out.toByteArray();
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
        int extraCount=0,extraBytes=0;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry())!=null) {
                String name=entry.getName();
                int max=switch(name) { case "manifest.json" -> 65536; case "classes.dex" -> MAX_DEX; case "signature.sig" -> 2048; default -> validExtra(name)?MAX_EXTRA_ENTRY:0; };
                if (max==0 || entry.isDirectory() || files.containsKey(name)) throw new IOException("unexpected archive entry");
                boolean extra=validExtra(name);
                if(extra&&++extraCount>MAX_EXTRA_COUNT)throw new IOException("too many extras");
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192]; int n, total=0;
                while ((n=zip.read(buffer))!=-1) { if ((total+=n)>max||(extra&&(extraBytes+=n)>MAX_EXTRAS)) throw new IOException("entry too large"); out.write(buffer,0,n); }
                files.put(name,out.toByteArray());
            }
        }
        byte[] manifest=files.get("manifest.json"), dex=files.get("classes.dex"), sig=files.get("signature.sig");
        if (manifest==null || manifest.length==0 || dex==null || dex.length<8 || sig==null || sig.length==0 ||
            dex[0]!='d'||dex[1]!='e'||dex[2]!='x'||dex[3]!='\n') throw new IOException("missing plugin payload");
        Map<String,byte[]> extras=new TreeMap<>();
        files.forEach((name,bytes)->{if(validExtra(name))extras.put(name,bytes);});
        byte[] signed=signatureInput(manifest,dex,extras);
        for (PublicKey key:keys) {
            String algorithm=switch(key.getAlgorithm()) { case "RSA" -> "SHA256withRSA"; case "EC" -> "SHA256withECDSA"; default -> null; };
            if(algorithm==null) continue;
            try {
                Signature verifier=Signature.getInstance(algorithm);
                verifier.initVerify(key); verifier.update(signed);
                if(verifier.verify(sig)) return new Verified(manifest,dex,extras);
            } catch (GeneralSecurityException ignored) { /* try remaining explicitly trusted keys */ }
        }
        throw new SignatureException("untrusted plugin");
    }
}
