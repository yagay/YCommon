import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.config.*;
import com.yagay.common.sdk.diagnostic.*;
import com.yagay.common.sdk.events.*;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class YFoundationTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory("foundation");
        try{
            var defaults=Map.<String,Object>of("enabled",true,"count",1,"name","demo");
            var store=new YConfigStore(temp.resolve("config").toFile(),defaults);
            check(store.patch(0,Map.of("count",2))==YConfigStore.Result.COMMITTED);
            check(store.patch(0,Map.of("count",3))==YConfigStore.Result.STALE);
            check(store.patch(1,Map.of("count",2))==YConfigStore.Result.UNCHANGED);
            try{store.patch(1,Map.of("count","bad"));throw new AssertionError();}catch(IllegalArgumentException expected){}
            check(store.patch(1,Map.of("count",5))==YConfigStore.Result.COMMITTED);
            store=new YConfigStore(temp.resolve("config").toFile(),defaults);
            check(store.snapshot().revision()==2&&store.snapshot().values().integer("count",0)==5);
            check(store.restorePrevious(2,true));
            check(store.snapshot().revision()==3&&store.snapshot().values().integer("count",0)==2);
            check(store.reset(3,List.of("count"))==YConfigStore.Result.COMMITTED);
            var delivery=new YConfigDelivery();check(delivery.persisted(3));check(!delivery.applied(3));
            var retryDelivery=new YConfigDelivery();check(retryDelivery.persisted(5));
            var attempt1=retryDelivery.beginAttempt(5);
            check(attempt1!=null&&retryDelivery.delivered(attempt1));
            check(retryDelivery.failed(attempt1,"TIMEOUT"));
            var attempt2=retryDelivery.beginAttempt(5);check(attempt2!=null&&!attempt1.equals(attempt2));
            check(!retryDelivery.applied(attempt1)&&!retryDelivery.delivered(5));
            check(retryDelivery.delivered(attempt2)&&retryDelivery.applied(attempt2));
            check(!retryDelivery.failed(attempt1,"OLD"));

            check(delivery.delivered(3));check(delivery.applied(3));check(!delivery.failed(3,"late"));
            check(delivery.persisted(4));check(!delivery.delivered(3));check(delivery.failed(4,"timeout"));
            try(var bus=new YEventBus(2)){
                AtomicInteger calls=new AtomicInteger();
                try(var lease=bus.subscribe("task.completed",e->calls.incrementAndGet())){
                    bus.publish("sample","task.completed","verified");
                    bus.publish("sample","task.completed","verified");
                    bus.publish("sample","task.completed","verified");
                    check(calls.get()==3);check(bus.since(0).gap());check(bus.since(1).events().size()==2);
                }
                bus.publish("sample","task.completed","verified");check(calls.get()==3);
            }
            var perf=new YPerformance(1);perf.record("work",10,false);perf.record("work",30,true);perf.record("other",1,false);
            check(perf.snapshot().get("work").maxNanos()==30&&perf.snapshot().get("work").errors()==1&&perf.dropped()==1);
            check(YPluginProtocol.descriptor("0.7.0","locale,status").advertises("locale"));
            try{YPluginProtocol.descriptor("0.7.0","locale,locale");throw new AssertionError();}catch(IllegalArgumentException expected){}
            List<String> trace=new ArrayList<>();
            var parent=new YCommon.Module(){public String id(){return "parent";}public AutoCloseable start(YCommon r){return ()->trace.add("parent");}};
            var child=new YCommon.Module(){public String id(){return "child";}public Set<String> dependencies(){return Set.of("parent");}public AutoCloseable start(YCommon r){return ()->trace.add("child");}};
            var sdk=YCommon.init(temp.resolve("logs").toFile(),"test",1,new YCommon.Options("test").module(parent).module(child));
            try(sdk){check(sdk.disableModule("parent"));check(trace.equals(List.of("child","parent")));
                check(YDiagnosticSnapshot.collect(sdk,perf).get("module.parent").equals("BLOCKED"));}
            check(sdk.awaitLogClosed(5000));
            var safe=YCommon.init(temp.resolve("logs").toFile(),"test",2,new YCommon.Options("test").module(parent).module(child).disableModule("parent"));
            try(safe){check(safe.diagnostics().modules().get("child").state()==YCommon.ModuleState.BLOCKED);}
            check(safe.awaitLogClosed(5000));
            byte[] invalid=Files.readAllBytes(temp.resolve("config"));invalid[10]^=1;Files.write(temp.resolve("config"),invalid);
            try{new YConfigStore(temp.resolve("config").toFile(),defaults);throw new AssertionError();}catch(java.io.IOException expected){}
        }finally{try(var paths=Files.walk(temp)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}}
        System.out.println("Foundation config, events, safety, metadata and diagnostics passed");
    }
}
