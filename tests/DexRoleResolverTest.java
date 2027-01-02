package com.yagay.hook.dex;
import com.yagay.hook.ApkInventory;
import java.util.*;

public final class DexRoleResolverTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static final Set<DexMatcher.Feature> REQUIRED=Set.of(DexMatcher.Feature.SIGNATURE,DexMatcher.Feature.CALL_GRAPH);
    static final DexMatcher.Policy POLICY=new DexMatcher.Policy(REQUIRED,55,10);
    static final String A="Lfixture/A;->pause()V",B="Lfixture/B;->pause()V",
        C="Lfixture/A;->stop()V",D="Lfixture/B;->stop()V";
    static DexMatcher.Candidate c(String s){return new DexMatcher.Candidate(s,REQUIRED);}
    static DexRoleResolver.Role role(String name,String... targets){
        return new DexRoleResolver.Role(name,POLICY,Arrays.stream(targets).map(DexRoleResolverTest::c).toList());
    }
    static boolean sameOwner(Map<String,DexMatcher.Candidate> m){
        return m.get("pause").descriptor().split(";")[0].equals(m.get("stop").descriptor().split(";")[0]);
    }
    public static void samplePause(){}
    public static void sampleStop(){}
    public static void main(String[] args)throws Exception{
        var roles=List.of(role("pause",A,B),role("stop",C));
        var result=DexRoleResolver.resolve(roles,10,100,DexRoleResolverTest::sameOwner);
        check(result.status()==DexRoleResolver.Status.MATCHED&&result.members().get("pause").descriptor().equals(A),
            "a locally ambiguous role must be resolved only by the complete relationship");
        var ambiguous=DexRoleResolver.resolve(List.of(role("pause",A,B),role("stop",C,D)),10,100,DexRoleResolverTest::sameOwner);
        check(ambiguous.status()==DexRoleResolver.Status.AMBIGUOUS&&ambiguous.members().isEmpty(),"two valid groups must not authorize either");
        var duplicate=DexRoleResolver.resolve(List.of(role("pause",A,A),role("stop",C)),10,100,DexRoleResolverTest::sameOwner);
        check(duplicate.status()==DexRoleResolver.Status.AMBIGUOUS,"duplicate definition must fail closed");
        var reused=DexRoleResolver.resolve(List.of(role("pause",A),role("stop",A)),10,100,m->true);
        check(reused.status()==DexRoleResolver.Status.MISSING,"same physical method cannot satisfy two roles");
        var bounded=DexRoleResolver.resolve(roles,10,1,DexRoleResolverTest::sameOwner);
        check(bounded.status()==DexRoleResolver.Status.OVER_LIMIT&&bounded.members().isEmpty(),"partial search must reject provisional winner");
        var pauseMethod=DexRoleResolverTest.class.getMethod("samplePause");
        var stopMethod=DexRoleResolverTest.class.getMethod("sampleStop");
        var actual=DexRoleResolver.resolve(List.of(role("pause",DexMatcher.descriptor(pauseMethod)),
            role("stop",DexMatcher.descriptor(stopMethod))),10,10,DexRoleResolverTest::sameOwner);
        var methods=DexRoleResolver.materializeRoles(actual,DexRoleResolverTest.class.getClassLoader(),
            (id,method)->id.equals("pause")?method.equals(pauseMethod):method.equals(stopMethod),
            group->group.get("pause").getDeclaringClass()==group.get("stop").getDeclaringClass());
        check(methods.get("pause").equals(pauseMethod)&&methods.get("stop").equals(stopMethod),"correct runtime methods retain role identity");
        try{DexRoleResolver.materializeRoles(actual,DexRoleResolverTest.class.getClassLoader(),(id,m)->!id.equals("stop"),m->true);
            throw new AssertionError("runtime-invalid member accepted");}catch(NoSuchMethodException expected){}
        int[] opens={0},closes={0};
        DexCore.Backend backend=new DexCore.Backend(){
            public String identity(){return "fixture";}
            public DexCore.Session open(String path){opens[0]++;return new DexCore.Session(){
                public Iterable<?> find(Object q){return path.equals("base")?(q.equals("pause")?List.of(A,B):List.of(C)):List.of();}
                public String descriptor(Object d){return (String)d;}
                public void close(){closes[0]++;}
            };}
        };
        var apk=new ApkInventory.Snapshot(List.of("base","split"),List.of(new ApkInventory.Dex("base","classes.dex",100,1),
            new ApkInventory.Dex("split","classes.dex",100,2)),"apk");
        try(var scan=new DexCore(backend,apk)){
            var resolved=scan.resolveRoles(List.of(new DexCore.RoleQuery("pause",new DexCore.Query("pause",d->REQUIRED),POLICY),
                new DexCore.RoleQuery("stop",new DexCore.Query("stop",d->REQUIRED),POLICY)),10,10,100,DexRoleResolverTest::sameOwner);
            check(resolved.status()==DexRoleResolver.Status.MATCHED&&opens[0]==2,"all roles must share multi-APK scan session");
            try{DexRoleResolver.materialize(resolved,DexRoleResolverTest.class.getClassLoader(),m->true,m->true);
                throw new AssertionError("unloaded class accepted");}catch(ClassNotFoundException expected){}
        }
        check(opens[0]==closes[0],"all bridges released");
        System.out.println("DexRoleResolverTest passed");
    }
}
