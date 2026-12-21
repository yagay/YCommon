import com.yagay.common.sdk.locale.*;
import java.util.*;

public class YLocalePolicyTest {
    public static void main(String[] args) {
        assert YLocalePolicy.LANGUAGES.size()==10;
        assert YLocalePolicy.resolve("inherit","ja").equals("ja");
        assert YLocalePolicy.resolve("de","ja").equals("de");
        assert YLocalePolicy.resolve("system","ja").equals("system");
        assert YLocalePolicy.resolve("inherit",null).equals("system");
        assert YLocalePolicy.supportedTag(Locale.TAIWAN).equals("zh-Hant");
        assert YLocalePolicy.supportedTag(Locale.CHINA).equals("zh-Hans");
        assert YLocalePolicy.supportedTag(Locale.forLanguageTag("zh-Hans-TW")).equals("zh-Hans");
        assert YLocalePolicy.supportedTag(Locale.ITALIAN).equals("en");
        assert YLocalePolicy.locale("system",Locale.JAPAN).equals(Locale.JAPAN);
        assert YLocaleFormatter.bytes(1024,Locale.US).equals("1 KiB");
        assert YLocaleFormatter.number(1234,Locale.GERMANY).equals("1.234");
        try { YLocalePolicy.validate("x-invalid",true); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        try { YLocalePolicy.validate("inherit",false); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        try { YLocaleFormatter.bytes(-1,Locale.US); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        System.out.println("Locale policy regressions passed");
    }
}
