import com.yagay.common.sdk.config.*;
import com.yagay.common.sdk.plugin.*;
import com.yagay.common.services.YUpdatePolicy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class YPlatformFoundationTest {
    private static YPluginPlan.Entry entry(String id,Set<String> req,Set<String> conflict){
        return new YPluginPlan.Entry(id,true,true,true,29,40,req,conflict);
    }
    public static void main(String[] args)throws Exception{
        var plan=YPluginPlan.resolve(List.of(entry("a",Set.of(),Set.of()),entry("b",Set.of("a"),Set.of()),
          entry("c",Set.of("d"),Set.of()),entry("d",Set.of("c"),Set.of()),entry("e",Set.of("c"),Set.of()),
          entry("f",Set.of(),Set.of("g")),entry("g",Set.of(),Set.of())),Set.of("a","b","c","d","e","f","g"),37);
        assert plan.order().equals(List.of("a","b"));
        assert plan.blocked().get("c").contains(YPluginPlan.Issue.CYCLE);
        assert plan.blocked().get("e").contains(YPluginPlan.Issue.DEPENDENCY);
        assert plan.blocked().get("f").contains(YPluginPlan.Issue.CONFLICT)&&plan.blocked().get("g").contains(YPluginPlan.Issue.CONFLICT);
        var version=YUpdatePolicy.Version.parse("v1.10.0");
        var release=new YUpdatePolicy.Release(version,false,31,YUpdatePolicy.Version.parse("0.12.0"),"notes","https://example.org");
        assert YUpdatePolicy.choose(YUpdatePolicy.Version.parse("1.9.9"),YUpdatePolicy.Version.parse("0.12.0"),37,false,List.of(release)).state()==YUpdatePolicy.State.AVAILABLE;
        assert YUpdatePolicy.choose(YUpdatePolicy.Version.parse("1.9.9"),YUpdatePolicy.Version.parse("0.12.0"),29,false,List.of(release)).state()==YUpdatePolicy.State.INCOMPATIBLE;
        Path dir=Files.createTempDirectory("yc-replica");Path config=dir.resolve("config");
        try{
            Map<String,Boolean> defaults=Map.of("enabled",false);
            var writer=new YConfigStore(config.toFile(),defaults);
            CountDownLatch initial=new CountDownLatch(1),updated=new CountDownLatch(1);
            try(var replica=new YConfigReplica(config.toFile(),defaults,250,snapshot->{
                if(snapshot.revision()==0)initial.countDown();
                if(snapshot.revision()==1&&Boolean.TRUE.equals(snapshot.values().snapshot().get("enabled")))updated.countDown();
                return true;
            },status->{})){
                assert initial.await(5,TimeUnit.SECONDS);
                assert writer.patch(0,Map.of("enabled",true))==YConfigStore.Result.COMMITTED;
                assert updated.await(5,TimeUnit.SECONDS);
            }
        }finally{try(var files=Files.walk(dir)){for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}}
        System.out.println("Platform foundation passed");
    }
}
