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
        directory.publish("unknown-project",Greeter.class,()->"new");directory.close();
        assert directory.size()==0;
        System.out.println("Direct typed service discovery passed");
    }
}
