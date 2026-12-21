import com.yagay.hook.YHookCoordinator;
public class YHookCoordinatorTest {
    public static void main(String[] args){
        var registry=new YHookCoordinator();
        var claim=new YHookCoordinator.Claim("a","cleanup","Ltarget;:method","visibility",YHookCoordinator.Access.MUTATE,1);
        var conflict=new YHookCoordinator.Claim("b","cleanup","Ltarget;:method","all",YHookCoordinator.Access.MUTATE,2);
        try(var lease=registry.reserve(claim,2)){
            assert registry.conflicts(conflict).size()==1;
            try{registry.reserve(conflict,2);throw new AssertionError();}catch(IllegalStateException expected){}
            var observation=new YHookCoordinator.Claim("b","observe","Ltarget;:method","all",YHookCoordinator.Access.OBSERVE,0);
            try(var other=registry.reserve(observation,2)){assert registry.snapshot().size()==2;}
            assert lease.run(()->{throw new IllegalStateException();})==YHookCoordinator.Outcome.FAILED;
            assert lease.run(()->{throw new IllegalStateException();})==YHookCoordinator.Outcome.ISOLATED;
            assert lease.run(()->{throw new AssertionError();})==YHookCoordinator.Outcome.SKIPPED;
            assert lease.evidence().errors()==2;
        }
        assert registry.snapshot().isEmpty();
        System.out.println("Hook ownership and failure isolation passed");
    }
}
