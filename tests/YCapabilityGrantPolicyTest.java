import com.yagay.common.sdk.plugin.YCapabilityGrantPolicy;
import com.yagay.common.sdk.plugin.YCapabilityProtocol;
import java.util.Set;

public final class YCapabilityGrantPolicyTest {
    private static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var hook=YCapabilityProtocol.parseToken("hook:demo.observe@1");
        var root=YCapabilityProtocol.parseToken("root:demo.identity@1");
        var id=new YCapabilityGrantPolicy.Identity("com.example.extension","a".repeat(64),100);
        var newer=new YCapabilityGrantPolicy.Revision(id,5,200);
        var t=YCapabilityGrantPolicy.reconcile(null,newer,Set.of(hook,root));
        t=YCapabilityGrantPolicy.setApproved(t,newer,Set.of(hook,root),root,true);
        check(t.approved().equals(Set.of(root)));
        var stale=new YCapabilityGrantPolicy.Revision(id,4,150);
        check(!YCapabilityGrantPolicy.setApproved(t,stale,Set.of(hook,root),hook,true).accepted());
        check(!YCapabilityGrantPolicy.reconcile(t,stale,Set.of(root)).accepted());
        var noRoot=new YCapabilityGrantPolicy.Revision(id,6,210);
        var reconciled=YCapabilityGrantPolicy.reconcile(t,noRoot,Set.of(hook));
        check(reconciled.approved().isEmpty());
        var rootAgain=new YCapabilityGrantPolicy.Revision(id,7,220);
        check(YCapabilityGrantPolicy.reconcile(reconciled,rootAgain,Set.of(hook,root)).approved().isEmpty());
        check(YCapabilityGrantPolicy.reconcile(t,rootAgain,Set.of(hook,root)).approved().equals(Set.of(root)));
        var reinstalled=new YCapabilityGrantPolicy.Identity("com.example.extension","a".repeat(64),202);
        check(YCapabilityGrantPolicy.reconcile(t,new YCapabilityGrantPolicy.Revision(reinstalled,9,225),Set.of(hook,root)).approved().isEmpty());
        var unsigned=new YCapabilityGrantPolicy.Identity("com.example.extension","b".repeat(64),100);
        check(YCapabilityGrantPolicy.reconcile(t,new YCapabilityGrantPolicy.Revision(unsigned,9,225),Set.of(hook,root)).approved().isEmpty());
        System.out.println("No inherited capability on reinstall, signer change or removed token; stale UI changes fail closed");
    }
}
