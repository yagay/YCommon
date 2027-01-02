package com.yagay.common.sdk.config;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
public final class YVersionedConfigTest {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    interface Checked {void run()throws Exception;}
    static void rejected(Checked c)throws Exception{
        try{c.run();throw new AssertionError("stale schema writer accepted");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("versioned-config");
        try{
            var path=dir.resolve("schema.bin").toFile();
            var initial=new YConfigStore.Schema("prefs",1,Map.of("old",false,"count",1,"obsolete","x"));
            var second=new YConfigStore.Schema("prefs",2,Map.of("enabled",false,"count",0L,"fresh",true));
            var third=new YConfigStore.Schema("prefs",3,Map.of("enabled",false,"volume",0L,"fresh",true,"mode","auto"));
            var old=YConfigStore.openVersioned(path,initial);
            var stale=YConfigStore.openVersioned(path,initial);
            check(old.patch(0,Map.of("old",true,"count",7,"obsolete","saved"))==YConfigStore.Result.COMMITTED,"seed persisted");
            var step1=new YConfigStore.SchemaStep(1,second,Map.of("old","enabled"),Set.of("obsolete"),
                Map.of("count",v->((Integer)v).longValue()));
            var step2=new YConfigStore.SchemaStep(2,third,Map.of("count","volume"),Set.of(),Map.of());
            byte[] before=Files.readAllBytes(path.toPath());
            var preview=old.previewSchema(List.of(step1,step2));
            check(preview.fromVersion()==1&&preview.toVersion()==3&&preview.revision()==1&&preview.steps()==2&&
                Arrays.equals(before,Files.readAllBytes(path.toPath())),"preview chain must be read-only");
            try{old.previewSchema(List.of(new YConfigStore.SchemaStep(1,second,Map.of("old","enabled"),Set.of(),Map.of())));
                throw new AssertionError("implicit loss or conversion accepted");}catch(IllegalArgumentException expected){}
            check(Arrays.equals(before,Files.readAllBytes(path.toPath())),"invalid plan touched journal");
            check(old.upgradeSchema(0,List.of(step1,step2))==YConfigStore.Result.STALE,"stale preview revision cannot apply");
            check(old.upgradeSchema(1,List.of(step1,step2))==YConfigStore.Result.COMMITTED,"one atomic multi-step upgrade");
            rejected(()->old.patch(2,Map.of("old",false)));
            rejected(()->stale.refresh());
            rejected(()->stale.restorePrevious(0,true));
            rejected(()->new YConfigStore(path,initial.defaults()));
            var updated=YConfigStore.openVersioned(path,third);
            check(updated.snapshot().revision()==2&&updated.schemaEpoch()==2&&updated.snapshot().values().flag("enabled",false)&&
                updated.snapshot().values().longValue("volume",0)==7&&updated.snapshot().values().text("mode","").equals("auto")&&
                !updated.snapshot().values().snapshot().containsKey("obsolete"),"typed migration values/epoch");
            rejected(()->YConfigStore.openVersioned(path,second));
            rejected(()->YConfigStore.openVersioned(path,new YConfigStore.Schema("prefs",3,
                Map.of("enabled",false,"volume",1L,"fresh",true,"mode","auto"))));
            check(updated.patch(2,Map.of("volume",42L))==YConfigStore.Result.COMMITTED,"new schema writer");
            check(updated.rollbackSchema(2,initial,true)==YConfigStore.Result.STALE,"rollback CAS");
            check(updated.rollbackSchema(3,initial,false)==YConfigStore.Result.UNCHANGED,"explicit confirmation required");
            check(updated.rollbackSchema(3,initial,true)==YConfigStore.Result.COMMITTED,"rollback to exact backed-up schema");
            var reverted=YConfigStore.openVersioned(path,initial);
            check(reverted.snapshot().revision()==4&&reverted.schemaEpoch()==4&&reverted.snapshot().values().integer("count",0)==7&&
                reverted.snapshot().values().text("obsolete","").equals("saved"),"rollback restores backup but never revision or epoch");
            rejected(()->stale.refresh());
            rejected(()->stale.patch(4,Map.of("old",false)));
            check(reverted.patch(4,Map.of("count",9))==YConfigStore.Result.COMMITTED,"fresh generation can still write");
            check(reverted.restorePrevious(5,true)&&reverted.snapshot().revision()==6&&reverted.snapshot().values().integer("count",0)==7,"same schema ordinary rollback");
            // If the current generation cannot be authenticated, a stale old writer
            // must never replace it using an older, same-schema backup.
            var corruptPath=dir.resolve("corrupt.bin").toFile();
            var corruptWriter=YConfigStore.openVersioned(corruptPath,initial);
            corruptWriter.patch(0,Map.of("old",true));corruptWriter.patch(1,Map.of("count",22));
            var corruptStale=YConfigStore.openVersioned(corruptPath,initial);
            corruptWriter.upgradeSchema(2,List.of(step1,step2));
            byte[] corrupted=Files.readAllBytes(corruptPath.toPath());
            corrupted[corrupted.length-1]^=1;Files.write(corruptPath.toPath(),corrupted);
            check(!corruptStale.restorePrevious(2,true),"corrupt new generation must not be overwritten by stale old backup");
            check(Arrays.equals(corrupted,Files.readAllBytes(corruptPath.toPath())),"corrupt file preserved for explicit recovery");
            // A legacy journal remains intact and is migrated only via explicit source snapshot.
            var legacyFile=dir.resolve("old.bin").toFile();var legacy=new YConfigStore(legacyFile,Map.of("old",false));
            legacy.patch(0,Map.of("old",true));
            rejected(()->YConfigStore.openVersioned(legacyFile,initial));
            var independent=YConfigStore.openVersioned(dir.resolve("new.bin").toFile(),initial);
            check(independent.importLegacy(legacy.snapshot().values().snapshot(),Map.of("old","old"))==YConfigStore.Result.COMMITTED,"fresh versioned import");
            check(new YConfigStore(legacyFile,Map.of("old",false)).snapshot().values().flag("old",false),"legacy remains unchanged");
            // Backup for the current epoch must match the requested exact schema; failed rollback is read-only.
            byte[] stable=Files.readAllBytes(path.toPath());
            rejected(()->reverted.rollbackSchema(6,second,true));
            check(Arrays.equals(stable,Files.readAllBytes(path.toPath())),"wrong rollback target preserves current data");
        }finally{try(var paths=Files.walk(dir)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("YVersionedConfigTest passed");
    }
}
