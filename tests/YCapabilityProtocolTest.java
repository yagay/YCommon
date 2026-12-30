import com.yagay.common.sdk.plugin.YCapabilityProtocol;
import java.util.Set;

public final class YCapabilityProtocolTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var hook=YCapabilityProtocol.parseToken("hook:demo.observe@1");
        var root=YCapabilityProtocol.parseToken("root:demo.identity@1");
        var v1=YCapabilityProtocol.parse("1;hook:demo.observe@1;root:demo.identity@1");
        check(v1.size()==2 && v1.contains(root) && v1.contains(hook));
        check(YCapabilityProtocol.partition(v1,Set.of(hook),Set.of(hook)).enabled().equals(Set.of(hook)));
        var next=YCapabilityProtocol.partition(v1,v1,Set.of(hook));
        check(next.awaitingApproval().equals(Set.of(root)));
        check(YCapabilityProtocol.partition(Set.of(root),v1,Set.of(hook)).enabled().isEmpty());
        for(String bad: new String[]{"", "2;hook:demo.observe@1", "1;root:any ;rm /@1", "1;hook:demo.observe@1;hook:demo.observe@1", "1;hook:demo.observe@0", "1;hook:demo.observe@1;"}) {
            try { YCapabilityProtocol.parse(bad); throw new AssertionError(bad); }
            catch(IllegalArgumentException expected) {}
        }
        System.out.println("Capability declarations: strict format, exact version matching, fail-closed and no inherited new grants");
    }
}
