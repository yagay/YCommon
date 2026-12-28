package com.yagay.common.sdk.plugin.hosted;

import com.yagay.common.sdk.plugin.YPluginProtocol;
import java.security.MessageDigest;
import java.util.*;

/** Immutable bounded payload derived from the already signature-verified host generation. */
public record YHostedTargetPayload(String id,byte[] dex,List<YHostedTargetSpec> targets) {
    public YHostedTargetPayload {
        if(!YPluginProtocol.validId(id)||dex==null||dex.length<8||dex.length>YHostedBundle.MAX_DEX)
            throw new IllegalArgumentException("target payload");
        dex=dex.clone();targets=Collections.unmodifiableList(new ArrayList<>(targets));
        if(targets.isEmpty()||targets.size()>64||targets.stream().map(t->Arrays.asList(t.targetPackage(),t.process(),t.entry())).distinct().count()!=targets.size())
            throw new IllegalArgumentException("target count or duplicate");
    }
    @Override public byte[] dex(){return dex.clone();}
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
}
