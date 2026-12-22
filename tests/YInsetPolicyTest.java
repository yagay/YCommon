import com.yagay.common.sdk.window.YInsetPolicy;
import com.yagay.common.sdk.window.YInsetPolicy.Edges;

public final class YInsetPolicyTest {
    private static void eq(Edges actual,Edges expected){if(!actual.equals(expected))throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        Edges base=new Edges(8,12,8,16), zero=new Edges(0,0,0,0);
        Edges gesture=new Edges(0,24,0,20), buttons=new Edges(0,24,0,48), cutout=new Edges(32,40,0,0), ime=new Edges(0,0,0,300);
        eq(YInsetPolicy.padding(base,gesture,zero,zero),new Edges(8,36,8,36));
        eq(YInsetPolicy.padding(base,buttons,zero,zero),new Edges(8,36,8,64));
        eq(YInsetPolicy.padding(base,buttons,cutout,ime),new Edges(40,52,8,316));
        eq(YInsetPolicy.padding(base,new Edges(0,0,55,0),zero,zero),new Edges(8,12,63,16));
        // Keyboard closes, rotation, bar-mode changes and repeated dispatch use original padding.
        for(int i=0;i<100;i++)eq(YInsetPolicy.padding(base,buttons,cutout,ime),new Edges(40,52,8,316));
        eq(YInsetPolicy.padding(base,buttons,zero,zero),new Edges(8,36,8,64));
        eq(YInsetPolicy.padding(base,zero,zero,zero),base);
        eq(YInsetPolicy.padding(new Edges(Integer.MAX_VALUE,0,0,0),cutout,zero,zero),new Edges(Integer.MAX_VALUE,40,0,0));
        System.out.println("Safe window geometry passed");
    }
}
