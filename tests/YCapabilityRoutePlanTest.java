import com.yagay.common.sdk.plugin.YCapabilityProtocol;
import com.yagay.common.sdk.plugin.YCapabilityRoutePlan;
import java.util.List;
import java.util.Map;

public final class YCapabilityRoutePlanTest {
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    public static void main(String[] args) {
        var view=YCapabilityProtocol.parseToken("hook:fixture.read@1");
        var modify=YCapabilityProtocol.parseToken("hook:fixture.write@1");
        var root=YCapabilityProtocol.parseToken("root:fixture.setting@1");
        var adapters=Map.of(view,new YCapabilityRoutePlan.Adapter("test.member",YCapabilityRoutePlan.Access.OBSERVE),
                modify,new YCapabilityRoutePlan.Adapter("test.member",YCapabilityRoutePlan.Access.MUTATE),
                root,new YCapabilityRoutePlan.Adapter("test.setting",YCapabilityRoutePlan.Access.MUTATE));
        var alpha=new YCapabilityRoutePlan.Lease("alpha",view);
        var beta=new YCapabilityRoutePlan.Lease("beta",view);
        var aWrite=new YCapabilityRoutePlan.Lease("alpha",modify);
        var bWrite=new YCapabilityRoutePlan.Lease("beta",modify);
        var aRoot=new YCapabilityRoutePlan.Lease("alpha",root);
        var bRoot=new YCapabilityRoutePlan.Lease("beta",root);
        var plan=YCapabilityRoutePlan.compile(adapters,List.of(alpha,beta,alpha,aWrite,bWrite,aRoot,bRoot));
        check(plan.routes().size()==2);
        var member=plan.routes().get("test.member");
        check(member.observers().equals(List.of(alpha,beta)));
        check(member.writer()==null && member.blockedWriters().equals(List.of(aWrite,bWrite)));
        check(plan.routes().get("test.setting").writer()==null);
        var next=YCapabilityRoutePlan.compile(adapters,List.of(alpha,aWrite,aRoot));
        check(next.routes().get("test.member").observers().equals(List.of(alpha)));
        check(next.routes().get("test.member").writer().equals(aWrite));
        check(next.routes().get("test.setting").writer().equals(aRoot));
        check(YCapabilityRoutePlan.compile(adapters,List.of()).routes().isEmpty());
        var unknown=new YCapabilityRoutePlan.Lease("alpha",YCapabilityProtocol.parseToken("root:fixture.other@1"));
        check(YCapabilityRoutePlan.compile(adapters,List.of(unknown)).unsupported().equals(List.of(unknown)));
        System.out.println("Identical routes deduplicate; two modifying clients block, uninstall leaves other observers intact");
    }
}
