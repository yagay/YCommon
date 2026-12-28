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
        }finally{f.delete();}
        System.out.println("YHostedBundle signature, tamper, trust and entry checks passed");
    }
}
