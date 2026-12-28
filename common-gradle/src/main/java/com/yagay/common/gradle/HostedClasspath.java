package com.yagay.common.gradle;

import org.gradle.api.GradleException;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.component.ModuleComponentIdentifier;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Export exactly the fully resolved runtime artifacts, not a random Gradle cache or app APK.
 * DEX compilation consumes these jars as classpath only; no dependency class is packaged. */
final class HostedClasspath {
    static void export(Configuration configuration,Path directory,ProjectSpec spec)throws IOException {
        if(Files.exists(directory))try(var files=Files.walk(directory)){
            for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
        }
        Files.createDirectories(directory);
        Set<String> seen=new TreeSet<>();
        List<String> inventory=new ArrayList<>();
        int index=0;
        var artifacts=new ArrayList<>(configuration.getIncoming().getArtifacts().getArtifacts());
        artifacts.sort(Comparator.comparing(a->a.getId().getDisplayName()));
        for(var artifact:artifacts){
            if(!(artifact.getId().getComponentIdentifier() instanceof ModuleComponentIdentifier id))
                throw new GradleException("Hosted classpath requires published Maven modules, not bundled app source: "+artifact.getId());
            String coordinate=id.getGroup()+":"+id.getModule()+":"+id.getVersion();
            if(id.getGroup().equals("com.yagay.ycommon")){
                if(!id.getVersion().equals(spec.version()))throw new GradleException("SDK version drift: "+coordinate);
                seen.add(id.getModule());
            }
            // The framework API is compileOnly in the host; refuse it in the exported runtime.
            if(id.getGroup().equals("io.github.libxposed")&&id.getModule().equals("api"))
                throw new GradleException("Unexpected framework API in host runtime");
            File file=artifact.getFile();
            String prefix=String.format(Locale.ROOT,"%04d-",++index)+id.getModule().replaceAll("[^A-Za-z0-9_.-]","_");
            if(file.getName().endsWith(".aar")){
                try(ZipFile zip=new ZipFile(file)){
                    var entries=zip.stream().filter(e->e.getName().equals("classes.jar")||e.getName().matches("libs/[^/]+\\.jar")).sorted(Comparator.comparing(e->e.getName())).toList();
                    int part=0;
                    for(var entry:entries)try(InputStream in=zip.getInputStream(entry)){
                        Path dest=directory.resolve(prefix+"-"+(++part)+".jar");Files.copy(in,dest);
                        inventory.add(coordinate+"\t"+dest.getFileName()+"\t"+sha(dest));
                    }
                }
            }else if(file.getName().endsWith(".jar")){
                Path dest=directory.resolve(prefix+".jar");Files.copy(file.toPath(),dest);
                inventory.add(coordinate+"\t"+dest.getFileName()+"\t"+sha(dest));
            }else throw new GradleException("Unexpected runtime artifact: "+file.getName());
        }
        for(String module:spec.modules())if(!seen.contains("common-"+module))
            throw new GradleException("Missing hosted SDK module "+module);
        Files.writeString(directory.resolve("sdk.version"),spec.version()+"\n");
        Files.writeString(directory.resolve("sdk.modules"),String.join("\n",new TreeSet<>(spec.modules()))+"\n");
        Files.write(directory.resolve("classpath.tsv"),inventory);
        if(inventory.isEmpty())throw new GradleException("Empty hosted SDK classpath");
    }
    private static String sha(Path file)throws IOException{
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            try(InputStream in=Files.newInputStream(file)){
                byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1)d.update(bytes,0,n);
            }
            return HexFormat.of().formatHex(d.digest());
        }catch(NoSuchAlgorithmException impossible){throw new IOException(impossible);}
    }
}
