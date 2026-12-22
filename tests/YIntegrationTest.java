import com.yagay.common.sdk.plugin.YProcessHookLease;
import java.nio.file.*;
import java.util.*;
public class YIntegrationTest {
    public static void main(String[] args)throws Exception{
        var member=String.class.getDeclaredMethod("length");
        try(var lease=YProcessHookLease.acquire(member,"first")){
            try{YProcessHookLease.acquire(member,"second");throw new AssertionError("conflict accepted");}catch(IllegalStateException expected){}
        }
        try(var lease=YProcessHookLease.acquire(member,"second")){}
        System.out.println("Process Hook lease checks passed");
    }
}
