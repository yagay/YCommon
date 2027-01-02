package com.yagay.common.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** Consumer contract generated from the SDK manifest, also used by the read-only
 * Python migration report. Resolved classpaths are checked independently of declarations. */
final class SdkIntegrationContract {
    static final Set<String> MODULES;
    static final Map<String,Set<String>> PROFILES,DEPENDENCIES;
    static final String XPOSED_VERSION;
    static{
        Properties metadata=new Properties();
        try(InputStream input=SdkIntegrationContract.class.getResourceAsStream("/ycommon-contract.properties")){
            if(input==null)throw new IllegalStateException("Missing generated SDK contract");
            metadata.load(input);
        }catch(IOException e){throw new IllegalStateException("Cannot load SDK contract",e);}
        MODULES=readSet(metadata.getProperty("modules"));
        XPOSED_VERSION=Objects.requireNonNull(metadata.getProperty("xposedApi"));
        Map<String,Set<String>> profiles=new TreeMap<>(),deps=new TreeMap<>();
        for(String key:metadata.stringPropertyNames()){
            if(key.startsWith("profile."))profiles.put(key.substring(8),readSet(metadata.getProperty(key)));
            if(key.startsWith("requires."))deps.put(key.substring(9),readSet(metadata.getProperty(key)));
        }
        PROFILES=Collections.unmodifiableMap(profiles);DEPENDENCIES=Collections.unmodifiableMap(deps);
        if(!MODULES.contains("core")||!DEPENDENCIES.keySet().equals(MODULES)||
            !MODULES.equals(PROFILES.get("hosted-full"))||!XPOSED_VERSION.matches("[0-9]+\\.[0-9]+\\.[0-9]+"))
            throw new IllegalStateException("Invalid generated SDK contract");
        for(var entry:DEPENDENCIES.entrySet())if(!MODULES.containsAll(entry.getValue())||entry.getValue().contains(entry.getKey()))
            throw new IllegalStateException("Invalid SDK module dependency");
        for(Set<String> profile:PROFILES.values())if(!missing(profile).isEmpty()||!MODULES.containsAll(profile))
            throw new IllegalStateException("Invalid SDK profile");
    }
    private static Set<String> readSet(String value){
        if(value==null)throw new IllegalStateException("Missing SDK contract value");
        Set<String> out=new TreeSet<>();
        if(!value.isEmpty())for(String part:value.split(",",-1)){
            if(!part.matches("[a-z][a-z0-9-]*")||!out.add(part))throw new IllegalStateException("Invalid SDK contract member");
        }
        return Collections.unmodifiableSet(out);
    }
    static Set<String> missing(Set<String> chosen){
        Set<String> missing=new TreeSet<>();
        if(!chosen.contains("core"))missing.add("core");
        for(String m:chosen)for(String d:DEPENDENCIES.getOrDefault(m,Collections.emptySet()))if(!chosen.contains(d))missing.add(d);
        return missing;
    }
    record Coordinate(String group,String name,String version){}
    private static boolean xposed(Coordinate m){return m.group().equals("io.github.libxposed")&&m.name().equals("api");}
    private static void checkSdk(ProjectSpec spec,Coordinate m,Set<String> resolved){
        if(!m.group().equals("com.yagay.ycommon"))return;
        if(!m.version().equals(spec.version()))throw new IllegalArgumentException("YCommon version drift: "+m.name());
        if(m.name().equals("common-bom"))return;
        if(!m.name().startsWith("common-")||!spec.modules().contains(m.name().substring(7)))
            throw new IllegalArgumentException("Undeclared YCommon artifact: "+m.name());
        resolved.add(m.name().substring(7));
    }
    static void validateRuntime(ProjectSpec spec,Collection<Coordinate> coordinates){
        Set<String> resolved=new HashSet<>();
        for(Coordinate m:coordinates){
            if(xposed(m))throw new IllegalArgumentException("libxposed API must be compileOnly; present on runtime classpath");
            checkSdk(spec,m,resolved);
        }
        Set<String> missing=new TreeSet<>(spec.modules());missing.removeAll(resolved);
        if(!missing.isEmpty())throw new IllegalArgumentException("Missing SDK modules: "+missing);
    }
    static void validateCompile(ProjectSpec spec,Collection<Coordinate> coordinates){
        boolean api=false;
        Set<String> resolved=new HashSet<>();
        for(Coordinate m:coordinates){
            checkSdk(spec,m,resolved);
            if(xposed(m)){
                if(!m.version().equals(XPOSED_VERSION))throw new IllegalArgumentException("Resolved libxposed API must match "+XPOSED_VERSION);
                api=true;
            }
        }
        if(spec.modules().contains("hook-modern")&&!api)throw new IllegalArgumentException("Missing compileOnly libxposed API");
    }
}
