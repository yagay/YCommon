package com.yagay.common.gradle;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** A deliberately limited TOML scalar subset. Unknown values fail closed rather than silently changing integration. */
public record ProjectSpec(String id, String version, String profile, Set<String> modules,
                          String entry, List<String> hosts, List<String> peers, boolean localeHost,
                          boolean generatedManifest,boolean autoHost,String repository,boolean launcherIcons) {
    public ProjectSpec(String id,String version,String profile,Set<String> modules,String entry,List<String> hosts,List<String> peers,boolean localeHost,boolean generatedManifest){
        this(id,version,profile,modules,entry,hosts,peers,localeHost,generatedManifest,false,"",false);
    }
    public ProjectSpec(String id,String version,String profile,Set<String> modules,String entry,List<String> hosts,List<String> peers,boolean localeHost,boolean generatedManifest,boolean autoHost){
        this(id,version,profile,modules,entry,hosts,peers,localeHost,generatedManifest,autoHost,"",false);
    }
    public ProjectSpec(String id,String version,String profile,Set<String> modules,String entry,List<String> hosts,List<String> peers,boolean localeHost,boolean generatedManifest,boolean autoHost,String repository){
        this(id,version,profile,modules,entry,hosts,peers,localeHost,generatedManifest,autoHost,repository,false);
    }
    private static final Set<String> MODULES = Set.of("core","ui","hook","hook-modern","dexkit","media","services","web","androidx","compose","files","sync","security","package");
    private static final Map<String,Set<String>> PROFILES = Map.ofEntries(
        Map.entry("standard", Set.of("core","services")), Map.entry("hook",Set.of("core","hook")),
        Map.entry("hook-modern",Set.of("core","hook","hook-modern","dexkit")),
        Map.entry("automation", Set.of("core","services","androidx")), Map.entry("media",Set.of("core","media","services")),
        Map.entry("expo",Set.of("core")), Map.entry("host",Set.of("core","ui")), Map.entry("minimal",Set.of("core")),
        Map.entry("hosted-full",MODULES),
        Map.entry("files",Set.of("core","services","files")),
        Map.entry("sync",Set.of("core","services","androidx","sync")),
        Map.entry("security",Set.of("core","services","security")),
        Map.entry("package",Set.of("core","services","package")),
        Map.entry("extended",Set.of("core","services","androidx","files","sync","security","package")));
    static ProjectSpec read(Path file, String pluginVersion) throws IOException {
        if(Files.size(file)>32768) throw new IllegalArgumentException("YCommon descriptor too large");
        return parse(Files.readString(file),pluginVersion);
    }
    static ProjectSpec parse(String text,String pluginVersion) {
        Map<String,String> values=new LinkedHashMap<>(); String section="";
        for(String raw:text.split("\\R")) {
            String line=raw.strip();
            if(line.isEmpty()||line.startsWith("#"))continue;
            if(line.matches("\\[(project|sdk|modules|plugin)\\]")) { section=line.substring(1,line.length()-1);continue; }
            int eq=line.indexOf('=');
            if(eq<1||section.isEmpty())throw new IllegalArgumentException("Invalid YCommon descriptor line");
            String key=section+"."+line.substring(0,eq).strip();
            String value=line.substring(eq+1).strip();
            if(!key.matches("(project\\.(id|profile)|sdk\\.version|modules\\.(core|ui|hook|hook-modern|dexkit|media|services|web|androidx|compose|files|sync|security|package)|plugin\\.(entry|hosts|peers|localeHost|generateManifest|autoHost|repository|launcherIcons))")
               ||values.putIfAbsent(key,value)!=null)throw new IllegalArgumentException("Unknown/duplicate key: "+key);
        }
        String id=str(values,"project.id",null);
        String version=str(values,"sdk.version",null);
        String profile=str(values,"project.profile","minimal");
        if(id==null||!id.matches("[a-z][a-z0-9_.-]{0,63}"))throw new IllegalArgumentException("project.id");
        if(version==null||!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-rc\\.[0-9]+)?")||!version.equals(pluginVersion))
            throw new IllegalArgumentException("SDK version must match Gradle plugin version: "+pluginVersion);
        if(!PROFILES.containsKey(profile))throw new IllegalArgumentException("Unknown profile: "+profile);
        Set<String> modules=new TreeSet<>(PROFILES.get(profile));
        for(String module:MODULES)if(values.containsKey("modules."+module)) {
            if(bool(values,"modules."+module,false))modules.add(module);else modules.remove(module);
        }
        if(profile.equals("hosted-full")&&!modules.equals(MODULES))throw new IllegalArgumentException("hosted-full must expose every SDK module");
        if(!modules.contains("core"))throw new IllegalArgumentException("core required");
        if((modules.contains("hook-modern")||modules.contains("dexkit"))&&!modules.contains("hook"))
            throw new IllegalArgumentException("hook-modern and dexkit require hook");
        String entry=str(values,"plugin.entry","");
        if(!entry.isEmpty()&&!pkg(entry))throw new IllegalArgumentException("Fully qualified entry class required");
        boolean generate=bool(values,"plugin.generateManifest",false);
        boolean launcherIcons=bool(values,"plugin.launcherIcons",false);
        if(launcherIcons&&(!generate||entry.isEmpty()))throw new IllegalArgumentException("Launcher management requires a generated plugin entry");
        if(!generate&&(!entry.isEmpty()||values.containsKey("plugin.hosts")||values.containsKey("plugin.peers")||values.containsKey("plugin.localeHost")||values.containsKey("plugin.autoHost")||values.containsKey("plugin.repository")||values.containsKey("plugin.launcherIcons")))
            throw new IllegalArgumentException("Plugin manifest settings require generateManifest=true");
        String repository=str(values,"plugin.repository","");
        if(!repository.isEmpty()&&(!repository.matches("[A-Za-z0-9-]{1,39}/[A-Za-z0-9_.-]{1,100}")||repository.endsWith("/.")||repository.endsWith("/..")))throw new IllegalArgumentException("plugin.repository");
        return new ProjectSpec(id,version,profile,Collections.unmodifiableSet(modules),entry,
            packages(str(values,"plugin.hosts","")),packages(str(values,"plugin.peers","")),bool(values,"plugin.localeHost",false),generate,bool(values,"plugin.autoHost",false),repository,launcherIcons);
    }
    private static boolean pkg(String p){return p.length()<=255&&p.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");}
    private static List<String> packages(String raw){
        if(raw.isEmpty())return List.of();
        LinkedHashSet<String> out=new LinkedHashSet<>();
        for(String p:raw.split(",",-1))if(!pkg(p.strip())||!out.add(p.strip())||out.size()>64)throw new IllegalArgumentException("Invalid package list");
        return List.copyOf(out);
    }
    private static String str(Map<String,String> m,String key,String fallback){
        String v=m.get(key); if(v==null)return fallback;
        if(!v.matches("\"[A-Za-z0-9_., /-]*\""))throw new IllegalArgumentException("Invalid string: "+key);
        return v.substring(1,v.length()-1);
    }
    private static boolean bool(Map<String,String> m,String key,boolean fallback){
        String v=m.get(key);if(v==null)return fallback;
        if(!v.equals("true")&&!v.equals("false"))throw new IllegalArgumentException("Invalid boolean: "+key);
        return Boolean.parseBoolean(v);
    }
}
