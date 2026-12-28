import com.yagay.common.sdk.plugin.hosted.YHostedBundle;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
public final class YHostedBundleTest {
    private static void write(File file,byte[] m,byte[] d,byte[] sig,boolean unexpected)throws Exception{
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(file))){
            for(var e:Map.of("manifest.json",m,"classes.dex",d,"signature.sig",sig).entrySet()){
                z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();
            }
            if(unexpected){z.putNextEntry(new ZipEntry("../bad"));z.write(1);z.closeEntry();}
        }
    }
    private static void writeExtras(File file,byte[] m,byte[] d,byte[] sig,Map<String,byte[]> extras)throws Exception{
        try(var z=new ZipOutputStream(new FileOutputStream(file))){
            var all=new TreeMap<>(extras);all.put("manifest.json",m);all.put("classes.dex",d);all.put("signature.sig",sig);
            for(var e:all.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}
        }
    }
    private static void reject(File f,PublicKey k)throws Exception{
        try{YHostedBundle.verify(f,List.of(k));throw new AssertionError("accepted invalid bundle");}
        catch(IOException|GeneralSecurityException expected){}
    }
    public static void main(String[] args)throws Exception{
        assert "hook".equals(com.yagay.common.sdk.diagnostic.YIssueClassifier.classify("NoSuchMethodException"));
        assert com.yagay.common.sdk.diagnostic.YIssueClassifier.summarize(java.util.List.of("ANR in app\nANR in app")).get("anr")==2;

        assert com.yagay.common.sdk.plugin.hosted.YHostedSdkVersion.compatible("1.0.0-rc.5","1.0.0-rc.4");
        assert !com.yagay.common.sdk.plugin.hosted.YHostedSdkVersion.compatible("1.0.0-rc.4","1.0.0-rc.5");
        assert com.yagay.common.sdk.plugin.hosted.YHostedSdkVersion.compatible("1.0.0","1.0.0-rc.5");
        assert !com.yagay.common.sdk.plugin.hosted.YHostedSdkVersion.compatible("2.0.0","1.0.0");

        var k=KeyPairGenerator.getInstance("RSA");k.initialize(2048);var pair=k.generateKeyPair();
        byte[] m="{\"id\":\"test\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] d={'d','e','x','\n','0','3','5',0,1};
        var signer=Signature.getInstance("SHA256withRSA");signer.initSign(pair.getPrivate());
        signer.update(YHostedBundle.signatureInput(m,d));byte[] sig=signer.sign();
        File f=File.createTempFile("yplugin",".zip");
        try{
            write(f,m,d,sig,false);
            if(!Arrays.equals(YHostedBundle.verify(f,List.of(pair.getPublic())).dex(),d))throw new AssertionError();
            reject(f,k.generateKeyPair().getPublic());
            d[8]=2;write(f,m,d,sig,false);reject(f,pair.getPublic());
            d[8]=1;write(f,m,d,sig,true);reject(f,pair.getPublic());
            var extras=Map.of("assets/ocr/model.bin",new byte[]{1,2,3},"lib/arm64-v8a/libmodel.so",new byte[]{4,5});
            writeExtras(f,m,d,sig,extras);reject(f,pair.getPublic());
            signer.initSign(pair.getPrivate());signer.update(YHostedBundle.signatureInput(m,d,extras));
            byte[] v2=signer.sign();writeExtras(f,m,d,v2,extras);
            var verified=YHostedBundle.verify(f,List.of(pair.getPublic()));
            assert Arrays.equals(verified.extras().get("assets/ocr/model.bin"),new byte[]{1,2,3});
            verified.extras().get("assets/ocr/model.bin")[0]=7;
            assert verified.extras().get("assets/ocr/model.bin")[0]==1;
            writeExtras(f,m,d,v2,Map.of("assets/ocr/model.bin",new byte[]{0,2,3},"lib/arm64-v8a/libmodel.so",new byte[]{4,5}));
            reject(f,pair.getPublic());
            assert !YHostedBundle.validExtra("assets/../escape");
            assert !YHostedBundle.validExtra("lib/x86/libbad.so");
            assert !YHostedBundle.validExtra("assets/");
            assert YHostedBundle.validExtra("resources.apk");
        }finally{f.delete();}
        System.out.println("YHostedBundle signature, tamper, trust and entry checks passed");
    }
}
