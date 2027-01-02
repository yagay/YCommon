package com.yagay.common.sdk.config;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
public final class YVersionedConfigReplicaTest{
    static void await(BooleanSupplier condition,String why)throws Exception{
        long deadline=System.nanoTime()+5_000_000_000L;
        while(!condition.getAsBoolean()){
            if(System.nanoTime()>=deadline)throw new AssertionError(why);
            Thread.sleep(10);
        }
    }
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("versioned-replica");
        try{
            var file=dir.resolve("config.bin").toFile();
            var first=new YConfigStore.Schema("settings",1,Map.of("enabled",false));
            var second=new YConfigStore.Schema("settings",2,Map.of("enabled",false,"new",true));
            var writer=YConfigStore.openVersioned(file,first);
            writer.patch(0,Map.of("enabled",true));
            var count=new AtomicInteger();
            try(var replica=YConfigReplica.versioned(file,first,0,250,s->{count.incrementAndGet();return true;},s->{})){
                await(()->replica.status().appliedRevision()==1,"initial versioned snapshot");
                writer.patch(1,Map.of("enabled",false));replica.signalRefresh();
                await(()->replica.status().appliedRevision()==2,"same-generation update");
                writer.upgradeSchema(2,List.of(new YConfigStore.SchemaStep(1,second,Map.of(),Set.of(),Map.of())));
                replica.signalRefresh();
                await(()->replica.status().state()==YConfigReplica.State.REJECTED,"new schema must stop old replica");
                var next=YConfigStore.openVersioned(file,second);
                next.rollbackSchema(3,first,true);replica.signalRefresh();
                await(()->replica.status().state()==YConfigReplica.State.REJECTED,"same schema with new epoch must reject old replica");
                var last=YConfigStore.openVersioned(file,first);
                last.patch(4,Map.of("enabled",true));replica.signalRefresh();
                try(var replacement=YConfigReplica.versioned(file,first,4,250,s->true,s->{})){
                    await(()->replacement.status().appliedRevision()==5,"new replica sees active generation");
                    Thread.sleep(350);
                    if(count.get()!=2||replica.status().appliedRevision()!=2)
                        throw new AssertionError("old replica applied new epoch");
                }
            }
        }finally{try(var paths=Files.walk(dir)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("YVersionedConfigReplicaTest passed");
    }
}
