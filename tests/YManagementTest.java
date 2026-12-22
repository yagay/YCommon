import com.yagay.common.sdk.plugin.*;
import com.yagay.common.sdk.diagnostic.*;
import java.util.*;
public class YManagementTest {
    public static void main(String[] args)throws Exception{
        var t=new YPluginStatusTracker();
        t.found("demo"); assert t.snapshot().registeredHooks()==0;
        t.registered("demo"); assert t.snapshot().runtime()==YPluginProtocol.Runtime.UNKNOWN;
        t.observed("demo"); assert t.snapshot().runtime()==YPluginProtocol.Runtime.READY;
        t.failed("demo"); assert t.snapshot().runtime()==YPluginProtocol.Runtime.DEGRADED;
        t.unregistered("demo"); assert t.snapshot().observedHooks()==0;
        t.stop(); assert t.snapshot().runtime()==YPluginProtocol.Runtime.STOPPED;
        var c=new YDiagnosticContributors();
        try(var registration=c.register("demo",()->Collections.singletonMap("count",7))){
            assert "7".equals(c.collect(1000).get("contributor.demo.metric.count"));
        }
        assert c.collect(1000).isEmpty();
        try(var registration=c.register("bad",()->Collections.singletonMap("token","secret"))){
            assert "FAILED".equals(c.collect(1000).get("contributor.bad.state"));
        }
        c.close();
        System.out.println("Management status and contributor checks passed");
    }
}
