package com.yagay.ydouyin;

import com.yagay.hook.ApkInventory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipEntry;

final class ApkInventoryTest {
    private static void check(boolean value){if(!value)throw new AssertionError("APK inventory");}
    private static void apk(Path path,int value,boolean code)throws Exception{
        try(var zip=new ZipOutputStream(Files.newOutputStream(path))){
            zip.putNextEntry(new ZipEntry(code?"classes2.dex":"assets/data"));
            var bytes=new byte[128];bytes[0]=(byte)value;zip.write(bytes);zip.closeEntry();
        }
    }
    static void run(){
        Path dir=null;
        try{
            dir=Files.createTempDirectory("apk-inventory");
            Path base=dir.resolve("base.apk"),split=dir.resolve("split.apk");apk(base,1,true);apk(split,2,false);
            var paths=ApkInventory.paths(base.toString(),new String[]{split.toString(),base.toString()});
            check(paths.size()==2);
            var a=ApkInventory.inspect(paths,"schema","pkg",1,2,"",1024,4096,4);
            check(a.dex().size()==1);check(a.fingerprint().length()==64);
            var b=ApkInventory.inspect(java.util.List.of(split.toString(),base.toString()),"schema","pkg",1,2,"",1024,4096,4);
            check(a.fingerprint().equals(b.fingerprint()));
            check(!a.fingerprint().equals(ApkInventory.inspect(paths,"schema","pkg",2,2,"",1024,4096,4).fingerprint()));
            check(!a.fingerprint().equals(ApkInventory.inspect(paths,"schema","pkg",1,2,"reset",1024,4096,4).fingerprint()));
            apk(base,3,true);
            check(!a.fingerprint().equals(ApkInventory.inspect(paths,"schema","pkg",1,2,"",1024,4096,4).fingerprint()));
            try{ApkInventory.inspect(paths,"schema","pkg",1,2,"",112,4096,4);throw new AssertionError("size limit");}catch(java.io.IOException expected){}
            Files.delete(split);
            try{ApkInventory.inspect(paths,"schema","pkg",1,2,"",1024,4096,4);throw new AssertionError("missing split");}catch(java.io.IOException expected){}
        }catch(Exception e){throw new AssertionError(e);}
        finally{if(dir!=null)try(var files=Files.list(dir)){for(Path p:files.toList())Files.deleteIfExists(p);}catch(Exception ignored){}if(dir!=null)try{Files.deleteIfExists(dir);}catch(Exception ignored){}}
    }
}
