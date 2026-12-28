import com.yagay.common.sdk.plugin.hosted.*;
import java.util.*;

public final class YHostedTargetsTest {
    private static void reject(Runnable r){
        try{r.run();throw new AssertionError("accepted invalid input");}catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        var config=new HashMap<String,String>();config.put("enabled","true");
        var spec=new YHostedTargetSpec("com.example.app","com.example.app:remote","com.example.plugin.Entry",config);
        config.clear();assert spec.config().containsKey("enabled");
        var system=new YHostedTargetSpec("android","system_server","com.example.plugin.Entry");
        assert system.targetPackage().equals("android");
        reject(()->new YHostedTargetSpec("com.example.app","com.other.app","com.example.plugin.Entry"));
        reject(()->new YHostedTargetSpec("android","other","com.example.plugin.Entry"));
        reject(()->new YHostedTargetSpec("com.example.app","com.example.app","com.yagay.common.Entry"));
        reject(()->YHostedTargetPayload.filename("../escape"));
        byte[] dex=new byte[]{100,101,120,10,0,0,0,0};
        var payload=new YHostedTargetPayload("example",dex,List.of(spec));
        var digest=payload.digest();dex[0]=0;payload.dex()[0]=0;
        assert digest.equals(payload.digest());
        assert digest.length()==64;
        reject(()->new YHostedTargetPayload("example",dex,List.of(spec,spec)));
        System.out.println("Hosted target contract passed");
    }
}
