import com.yagay.common.sdk.YServiceDirectory;

public final class YServiceDirectoryTest {
    interface Greeter {String greet();}
    public static void main(String[] args)throws Exception{
        var directory=new YServiceDirectory();
        assert directory.find(Greeter.class).isEmpty();
        try(var lease=directory.publish("any-owner",Greeter.class,()->"hello")){
            assert directory.invoke(Greeter.class,Greeter::greet).equals("hello");
            try{directory.publish("another-owner",Greeter.class,()->"duplicate");throw new AssertionError();}catch(IllegalStateException expected){}
        }
        assert directory.find(Greeter.class).isEmpty();
        Greeter same=()->"new";
        var old=directory.publish("unknown-project",Greeter.class,same);
        old.close();
        var current=directory.publish("unknown-project",Greeter.class,same);
        old.close();
        assert directory.require(Greeter.class)==same;
        current.close();
        directory.close();
        assert directory.size()==0;
        try(var contributors=new com.yagay.common.sdk.diagnostic.YDiagnosticContributors()){
            com.yagay.common.sdk.diagnostic.YDiagnosticContributors.Contributor source=()->java.util.Collections.singletonMap("count",1);
            var stale=contributors.register("test",source);
            stale.close();
            try(var live=contributors.register("test",source)){
                stale.close();
                assert contributors.collect(1000).get("contributor.test.metric.count").equals("1");
            }
        }
        var metrics=new com.yagay.common.sdk.diagnostic.YPerformance(2);
        assert metrics.measure("test",()->42)==42;
        try{metrics.measure("test",()->{throw new java.io.IOException("expected");});throw new AssertionError();}
        catch(java.io.IOException expected){}
        assert metrics.snapshot().get("test").calls()==2;
        assert metrics.snapshot().get("test").errors()==1;
        System.out.println("Direct typed service discovery passed");
    }
}
