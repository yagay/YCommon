import com.yagay.common.sdk.diagnostic.YAppProcessDiagnostics;
import com.yagay.common.sdk.plugin.*;
import java.nio.file.*;
import java.util.UUID;

public final class YMultiProcessTest {
    public static void main(String[] args)throws Exception{
        Path files=Files.createTempDirectory("ymulti");
        try{
            Path logs=files.resolve("ycommon/logs");
            Path one=logs.resolve(UUID.randomUUID().toString()),two=logs.resolve(UUID.randomUUID().toString());
            Files.createDirectories(one);Files.createDirectories(two);
            Files.writeString(one.resolve("one.log"),"password=secret1\nhello");
            Files.writeString(two.resolve("two.log"),"https://example.com/private\nworld");
            Path privateFile=files.resolve("private.log");Files.writeString(privateFile,"DO NOT EXPORT");
            boolean symlinkCreated=false;
            try{Files.createSymbolicLink(one.resolve("link.log"),privateFile);symlinkCreated=true;}
            catch(UnsupportedOperationException|java.nio.file.FileSystemException unavailable){
                System.out.println("Symlink check skipped: " + unavailable.getClass().getSimpleName());
            }
            var snapshot=YAppProcessDiagnostics.collect(files);
            assert snapshot.processes()==2 && snapshot.tails().size()==2;
            String content=snapshot.tails().values().toString();
            assert content.contains("hello")&&content.contains("world")&&!content.contains("secret1")&&!content.contains("example.com");
            if(symlinkCreated)assert !content.contains("DO NOT EXPORT");
            long now=System.currentTimeMillis();
            var ready=new YPluginProtocol.Status(YPluginProtocol.Runtime.READY,now-100,2,1,0);
            var bad=new YPluginProtocol.Status(YPluginProtocol.Runtime.DEGRADED,now-50,1,0,1);
            YProcessStatusJournal.publish(files,"org.demo",ready,now);
            YProcessStatusJournal.publish(files,"org.demo:worker",bad,now);
            var recent=YProcessStatusJournal.read(files,now+1,1000);
            assert recent.recent()==2&&recent.aggregate().runtime()==YPluginProtocol.Runtime.DEGRADED&&recent.aggregate().registeredHooks()==3;
            YProcessStatusJournal.publish(files,"org.demo:worker",YPluginProtocol.Status.unknown(),now+2);
            assert YProcessStatusJournal.read(files,now+3,1000).aggregate().runtime()==YPluginProtocol.Runtime.READY;
            var stale=YProcessStatusJournal.read(files,now+2000,1000);
            assert stale.recent()==0&&stale.expired()==2&&stale.aggregate().runtime()==YPluginProtocol.Runtime.UNKNOWN;
        }finally{try(var stream=Files.walk(files)){for(Path p:stream.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("Multiprocess diagnostics and journal passed");
    }
}
