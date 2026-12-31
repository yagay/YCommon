package com.yagay.common.sdk.plugin.hosted;

import android.content.Context;
import android.content.res.Resources;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Isolated host-side resource/asset/native generation, created only from a verified package.
 * Resources are accessed explicitly; host theme remains owned by Common. */
public final class YHostedPluginResources implements AutoCloseable {
    private final Path directory;
    private final Resources resources;
    private boolean closed;
    private YHostedPluginResources(Path directory,Resources resources){this.directory=directory;this.resources=resources;}
    static YHostedPluginResources unpack(Context app,Map<String,byte[]> extras)throws IOException{
        if(extras.isEmpty())return new YHostedPluginResources(null,null);
        Path dir=Files.createTempDirectory(app.getCodeCacheDir().toPath(),"hosted-res-");
        try{
            for(var entry:extras.entrySet()){
                if(!YHostedBundle.validExtra(entry.getKey()))throw new IOException("invalid asset path");
                Path file=dir.resolve(entry.getKey()).normalize();
                if(!file.startsWith(dir))throw new IOException("asset traversal");
                Files.createDirectories(file.getParent());
                try(FileOutputStream output=new FileOutputStream(file.toFile())){
                    output.write(entry.getValue());output.getFD().sync();
                }
                if(!file.toFile().setReadOnly())throw new IOException("cannot mark payload read-only");
            }
            Resources resources=null;Path apk=dir.resolve("resources.apk");
            if(Files.isRegularFile(apk)){
                verifyResourceApk(apk);
                var pm=app.getPackageManager();
                var info=pm.getPackageArchiveInfo(apk.toString(),0);
                if(info==null||info.applicationInfo==null||info.packageName.equals(app.getPackageName()))throw new IOException("invalid resource APK");
                info.applicationInfo.sourceDir=apk.toString();info.applicationInfo.publicSourceDir=apk.toString();
                try{resources=pm.getResourcesForApplication(info.applicationInfo);}
                catch(android.content.pm.PackageManager.NameNotFoundException error){throw new IOException("resources unavailable",error);}
            }
            return new YHostedPluginResources(dir,resources);
        }catch(IOException|RuntimeException|LinkageError error){
            try{remove(dir);}catch(IOException ignored){}
            throw error;
        }
    }
    private static void verifyResourceApk(Path path)throws IOException{
        long total=0;int count=0;
        Set<String> names=new HashSet<>();
        try(ZipFile zip=new ZipFile(path.toFile())){
            var entries=zip.entries();
            while(entries.hasMoreElements()){
                var entry=entries.nextElement();String name=entry.getName();
                if(!names.add(name)||++count>10000||name.startsWith("/")||name.contains("../")||name.contains("\\")||
                   name.matches("classes[0-9]*\\.dex")||name.startsWith("lib/")||entry.getSize()<0||
                   (total+=entry.getSize())>64L*1024*1024)throw new IOException("invalid resource APK entry");
            }
            if(!names.contains("AndroidManifest.xml")||!names.contains("resources.arsc"))throw new IOException("resource APK missing table");
        }
    }
    /** Null when the plugin declares no resource APK. No host resource identifiers are returned. */
    public synchronized Resources resources(){check();return resources;}
    /** Resolve isolated plugin resources in the current Common page locale and density.
     * Call on the host UI thread; never mutate the host's Resources. */
    @SuppressWarnings("deprecation")
    public synchronized Resources resources(Context themedContext){
        check();
        if(resources!=null)resources.updateConfiguration(
            new android.content.res.Configuration(themedContext.getResources().getConfiguration()),
            themedContext.getResources().getDisplayMetrics());
        return resources;
    }
    /** Open a verified asset by relative name. The caller owns the returned stream. */
    public synchronized InputStream openAsset(String name)throws IOException{
        check();String full="assets/"+name;
        if(directory==null||!YHostedBundle.validExtra(full))throw new FileNotFoundException("asset unavailable");
        return Files.newInputStream(directory.resolve(full));
    }
    String nativePath(){
        if(directory==null)return null;
        Path lib=directory.resolve("lib/arm64-v8a");
        return Files.isDirectory(lib)?lib.toString():null;
    }
    /** Signed target-process native libraries from this plugin generation, bounded and read-only. */
    Map<String,byte[]> nativeLibraries()throws IOException{
        check();
        if(directory==null)return Collections.emptyMap();
        Path lib=directory.resolve("lib/arm64-v8a");
        if(!Files.isDirectory(lib))return Collections.emptyMap();
        Map<String,byte[]> out=new TreeMap<>();
        try(var files=Files.list(lib)){
            for(Path file:files.sorted().toArray(Path[]::new)){
                if(out.size()>=16)break;
                String name=file.getFileName().toString();
                if(!YHostedTargetPayload.validLibraryName(name)||Files.isSymbolicLink(file)||!Files.isRegularFile(file))continue;
                long size=Files.size(file);
                if(size<8||size>YHostedBundle.MAX_EXTRA_ENTRY)continue;
                out.put(name,Files.readAllBytes(file));
            }
        }
        return Collections.unmodifiableMap(out);
    }
    private void check(){if(closed)throw new IllegalStateException("resources closed");}
    private static void remove(Path dir)throws IOException{
        if(dir==null)return;
        try(var files=Files.walk(dir)){
            for(Path file:files.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(file);
        }
    }
    @Override public synchronized void close()throws IOException{
        if(!closed){closed=true;remove(directory);}
    }
}
