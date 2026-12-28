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
        var log=new YHostedTargetEventLog(2);
        var e1=log.record("yparam","com.example.app","hook.skipped");
        var e2=log.record("ydiag","android","activity_create");
        var e3=log.record("ydiag","com.example.app","webview_load");
        assert log.snapshot().size()==2;
        var full=log.since(0);
        assert full.gap() && full.newest()==e3.sequence() && full.entries().size()==2;
        var tail=log.since(e2.sequence());
        assert !tail.gap() && tail.entries().size()==1 && tail.entries().get(0).code().equals("webview_load");
        assert e1.sequence()<e2.sequence();
        reject(()->log.record("BAD","com.example.app","ok"));
        reject(()->log.record("yparam","not a package","ok"));
        reject(()->log.record("yparam","com.example.app","https://secret.example"));
        System.out.println("Hosted target contract passed");
    }
}
