import com.yagay.common.sdk.plugin.YPluginProtocol;
public final class YPluginProtocolTest {
    public static void main(String[] args) {
        assert YPluginProtocol.validId("yfloat");
        assert !YPluginProtocol.validId("../bad");
        assert YPluginProtocol.validPackage("com.yagay.YSuite");
        assert !YPluginProtocol.validPackage("com.yagay/YSuite");
        assert YPluginProtocol.hostPackage("com.yagay.YSuite.plugins");
        assert !YPluginProtocol.hostPackage("com.yagay.YSuite.fake");
        assert YPluginProtocol.support(1,0)==YPluginProtocol.Support.LEGACY;
        assert YPluginProtocol.support(1,1)==YPluginProtocol.Support.COMPATIBLE;
        assert YPluginProtocol.support(2,1)==YPluginProtocol.Support.UNSUPPORTED;
        assert YPluginProtocol.support(1,2)==YPluginProtocol.Support.AMBIGUOUS;
        assert YPluginProtocol.Status.unknown().runtime()==YPluginProtocol.Runtime.UNKNOWN;
        try { new YPluginProtocol.Status(YPluginProtocol.Runtime.READY,1,1,2,0); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}
        System.out.println("YPlugin protocol contract passed");
    }
}
