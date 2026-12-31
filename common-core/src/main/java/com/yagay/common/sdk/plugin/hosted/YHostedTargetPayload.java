package com.yagay.common.sdk.plugin.hosted;

import com.yagay.common.sdk.plugin.YPluginProtocol;
import java.security.MessageDigest;
import java.util.*;

/** Immutable bounded payload derived from the already signature-verified host generation. */
public record YHostedTargetPayload(String id,byte[] dex,List<YHostedTargetSpec> targets,Map<String,byte[]> libraries) {
    public YHostedTargetPayload(String id,byte[] dex,List<YHostedTargetSpec> targets) {
        this(id,dex,targets,Collections.emptyMap());
    }
    public YHostedTargetPayload {
        if(!YPluginProtocol.validId(id)||dex==null||dex.length<8||dex.length>YHostedBundle.MAX_DEX)
            throw new IllegalArgumentException("target payload");
        dex=dex.clone();targets=Collections.unmodifiableList(new ArrayList<>(targets));
        if(targets.isEmpty()||targets.size()>64||targets.stream().map(t->Arrays.asList(t.targetPackage(),t.process(),t.entry())).distinct().count()!=targets.size())
            throw new IllegalArgumentException("target count or duplicate");
        Map<String,byte[]> copy=new TreeMap<>();
        if(libraries!=null){
            if(libraries.size()>16)throw new IllegalArgumentException("target library count");
            long total=0;
            for(var entry:libraries.entrySet()){
                String name=entry.getKey();byte[] bytes=entry.getValue();
                if(!validLibraryName(name)||bytes==null||bytes.length<8||bytes.length>YHostedBundle.MAX_EXTRA_ENTRY)
                    throw new IllegalArgumentException("target library");
                total+=bytes.length;
                if(total>YHostedBundle.MAX_EXTRAS)throw new IllegalArgumentException("target library total");
                copy.put(name,bytes.clone());
            }
        }
        libraries=Collections.unmodifiableMap(copy);
    }
    @Override public byte[] dex(){return dex.clone();}
    @Override public Map<String,byte[]> libraries(){
        Map<String,byte[]> copy=new TreeMap<>();
        libraries.forEach((name,bytes)->copy.put(name,bytes.clone()));
        return Collections.unmodifiableMap(copy);
    }
    public String digest(){return sha256(dex);}
    public static String sha256(byte[] bytes){
        try{
            StringBuilder out=new StringBuilder(64);
            for(byte v:MessageDigest.getInstance("SHA-256").digest(bytes)){
                out.append(Character.forDigit((v>>>4)&15,16)).append(Character.forDigit(v&15,16));
            }
            return out.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public static String filename(String id){
        if(!YPluginProtocol.validId(id))throw new IllegalArgumentException("plugin id");
        return "hosted-"+id+".dex";
    }
    public static boolean validLibraryName(String name){
        return name!=null&&name.length()<=80&&name.matches("lib[A-Za-z0-9_.-]+\\.so")&&
                YHostedBundle.validExtra("lib/arm64-v8a/"+name);
    }
    public static String libraryFilename(String id,String name){
        if(!YPluginProtocol.validId(id)||!validLibraryName(name))throw new IllegalArgumentException("plugin id or library name");
        return "hosted-"+id+"-"+name;
    }
}
