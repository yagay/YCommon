package com.yagay.common.sdk.config;
import java.nio.file.Files;
import java.util.*;
public final class YConfigMigrationTest {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("config-migration");
        try{
            var file=dir.resolve("prefs").toFile();var defaults=Map.of("background",false,"volume",10,"other",true);
            var a=new YConfigStore(file,defaults);var b=new YConfigStore(file,defaults);
            var legacy=Map.of("old_bg",true,"old_volume",20,"secret","do not import");
            var mappings=Map.of("old_bg","background","old_volume","volume");
            var preview=a.previewLegacy(legacy,mappings);
            check(preview.mapped()==2&&preview.ignored()==1&&a.snapshot().revision()==0&&!file.exists(),"preview counts only, no write");
            try{a.importLegacy(Map.of("old_bg","true"),mappings);throw new AssertionError("wrong types imported");}
            catch(IllegalArgumentException expected){}
            check(!file.exists(),"reject all invalid changes before persisting");
            try{a.importLegacy(legacy,Map.of("old_bg","background","other","background"));throw new AssertionError("ambiguous mapping");}
            catch(IllegalArgumentException expected){}
            check(a.importLegacy(legacy,mappings)==YConfigStore.Result.COMMITTED,"import first snapshot");
            check(b.importLegacy(Map.of("old_bg",false),mappings)==YConfigStore.Result.STALE,"second writer cannot overwrite first");
            var after=new YConfigStore(file,defaults).snapshot();
            check(after.revision()==1&&after.values().flag("background",false)&&after.values().integer("volume",0)==20&&after.values().flag("other",false)&&!after.values().snapshot().containsKey("secret"),"strict mapping and default preservation");
            check(a.importLegacy(legacy,mappings)==YConfigStore.Result.STALE,"repeat import must not overwrite later config");
        }finally{try(var paths=Files.walk(dir)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("YConfigMigrationTest passed");
    }
}
