package com.yagay.hook.dex;
import com.yagay.hook.ApkInventory;
import java.nio.file.Files;
import java.util.*;
public final class DexRoleDiscoveryTest {
    public static void first(){}
    public static void second(){}
    public static void third(){}
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("dex-groups");
        try{
            var f=Set.of(DexMatcher.Feature.SIGNATURE,DexMatcher.Feature.CALL_GRAPH);
            var p=new DexMatcher.Policy(f,55,10);
            String first=DexMatcher.descriptor(DexRoleDiscoveryTest.class.getMethod("first"));
            String second=DexMatcher.descriptor(DexRoleDiscoveryTest.class.getMethod("second"));
            String third=DexMatcher.descriptor(DexRoleDiscoveryTest.class.getMethod("third"));
            int[] scans={0};
            var bResults=new ArrayList<>(List.of(second));
            DexCore.Backend backend=new DexCore.Backend(){
                public String identity(){return "fixture";}
                public DexCore.Session open(String path){return new DexCore.Session(){
                    public Iterable<?> find(Object q){scans[0]++;return q.equals("first")?List.of(first):bResults;}
                    public String descriptor(Object d){return (String)d;}
                    public void close(){}
                };}
            };
            var apk=new ApkInventory.Snapshot(List.of("base"),List.of(new ApkInventory.Dex("base","classes.dex",100,1)),"apk1");
            var project=new YDexEngine.ProjectAdapter("project","process",DexRoleDiscoveryTest.class.getClassLoader(),apk);
            var rules=List.of(new DexCore.RoleQuery("a",new DexCore.Query("first",d->f),p),new DexCore.RoleQuery("b",new DexCore.Query("second",d->f),p));
            var contract=new DexRoleDiscovery.Contract("media","1",rules,10,10,100);
            var cache=new DexCache(dir.toFile());
            var discovery=new DexRoleDiscovery(project,backend,cache);
            var scanned=discovery.discover(contract,false,10000,g->true,(role,m)->true,g->true);
            check(scanned.source()==DexRoleDiscovery.Source.SCAN&&scanned.methods().size()==2&&scans[0]==2,"first discovery must scan and validate all roles");
            var cached=discovery.discover(contract,false,10000,g->true,(role,m)->true,g->true);
            check(cached.source()==DexRoleDiscovery.Source.CACHE&&scans[0]==2&&cached.methods().get("b").getName().equals("second"),"fingerprint cache must retain exact group");
            try{discovery.discover(contract,false,10000,g->true,(role,m)->!role.equals("b"),g->true);throw new AssertionError("invalid runtime cache accepted");}
            catch(NoSuchMethodException expected){}
            check(scans[0]==4,"runtime rejection of cached group must rescan but never authorize invalid methods");
            discovery.discover(contract,false,10000,g->true,(role,m)->true,g->true);
            check(scans[0]==6,"failed verification must not leave cache");
            var changedProject=new YDexEngine.ProjectAdapter("project","process",project.loader(),new ApkInventory.Snapshot(apk.paths(),apk.dex(),"apk2"));
            var changed=new DexRoleDiscovery(changedProject,backend,cache).discover(contract,false,10000,g->true,(role,m)->true,g->true);
            check(changed.source()==DexRoleDiscovery.Source.SCAN&&scans[0]==8,"changed APK fingerprint invalidates entire group");
            bResults.add(third);
            var ambiguous=discovery.discover(contract,true,10000,g->true,(role,m)->true,g->true);
            check(ambiguous.result().status()==DexRoleResolver.Status.AMBIGUOUS&&ambiguous.methods().isEmpty(),"forced ambiguous scan must reject group");
            check(discovery.discover(contract,false,10000,g->true,(role,m)->true,g->true).source()==DexRoleDiscovery.Source.SCAN,"forced failure cannot retain prior cache");
        }finally{try(var paths=Files.walk(dir)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}}
        System.out.println("DexRoleDiscoveryTest passed");
    }
}
