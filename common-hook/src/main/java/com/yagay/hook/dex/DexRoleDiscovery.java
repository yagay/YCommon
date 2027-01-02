package com.yagay.hook.dex;

import java.io.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Worker-owned complete group discovery. A cache hit is only an optimization:
 * every group rechecks role policy, structural relationship and runtime contract.
 * Consumer revision must change whenever searches, relationships or validation change. */
public final class DexRoleDiscovery {
    public enum Source { CACHE, SCAN }
    public record Contract(String id,String revision,List<DexCore.RoleQuery> roles,
                           int perRoleLimit,int groupMargin,int maxNodes){
        public Contract{
            if(id==null||!id.matches("[A-Za-z0-9_.-]{1,100}")||revision==null||revision.trim().isEmpty()||revision.length()>200||
                roles==null||roles.size()<2||roles.size()>16||perRoleLimit<1||perRoleLimit>10000||
                groupMargin<1||maxNodes<1||maxNodes>100000)throw new IllegalArgumentException("role contract");
            roles=Collections.unmodifiableList(new ArrayList<>(roles));
            Set<String> ids=new HashSet<>();
            for(var role:roles)if(!ids.add(role.id()))throw new IllegalArgumentException("duplicate role");
        }
    }
    public record Discovery(Source source,DexRoleResolver.Result result,Map<String,Method> methods){
        public Discovery{methods=Collections.unmodifiableMap(new LinkedHashMap<>(methods));}
    }
    private final YDexEngine.ProjectAdapter project;
    private final DexCore.Backend backend;
    private final DexCache cache;
    private final String scope;
    public DexRoleDiscovery(YDexEngine.ProjectAdapter project,DexCore.Backend backend,DexCache cache){
        this.project=Objects.requireNonNull(project);this.backend=Objects.requireNonNull(backend);this.cache=Objects.requireNonNull(cache);
        scope=DexCache.fingerprint("role-group-v1",project.scope());
    }
    private String identity(Contract c){
        List<String> parts=new ArrayList<>(Arrays.asList("role-group-v1",project.apk().fingerprint(),backend.identity(),
            c.id(),c.revision(),Integer.toString(c.perRoleLimit()),Integer.toString(c.groupMargin()),Integer.toString(c.maxNodes())));
        for(var role:c.roles()){
            parts.add(role.id());parts.add(Integer.toString(role.policy().minScore()));parts.add(Integer.toString(role.policy().margin()));
            for(var f:DexMatcher.Feature.values())if(role.policy().required().contains(f))parts.add(f.name());
            parts.add("end-role");
        }
        return DexCache.fingerprint(parts.toArray(new String[0]));
    }
    public Discovery discover(Contract contract,boolean force,long maxMillis,
            Predicate<Map<String,DexMatcher.Candidate>> relationship,BiPredicate<String,Method> memberValid,
            Predicate<Map<String,Method>> groupValid)throws Exception{
        Objects.requireNonNull(contract);Objects.requireNonNull(relationship);Objects.requireNonNull(memberValid);Objects.requireNonNull(groupValid);
        if(maxMillis<0||maxMillis>300000)throw new IllegalArgumentException("discovery budget");
        if(Thread.currentThread().isInterrupted())throw new InterruptedException("role discovery interrupted");
        String key=contract.id(),identity=identity(contract);
        String saved=force?null:cache.read(scope,key,identity);
        if(saved!=null){
            List<DexRoleResolver.Role> candidates=decode(saved,contract);
            if(candidates!=null){
                var resolved=DexRoleResolver.resolve(candidates,contract.groupMargin(),contract.maxNodes(),relationship);
                if(resolved.status()==DexRoleResolver.Status.MATCHED){
                    try{
                        Map<String,Method> verified=DexRoleResolver.materializeRoles(resolved,project.loader(),memberValid,groupValid);
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException("role discovery interrupted");
                        return new Discovery(Source.CACHE,resolved,verified);
                    }catch(NoSuchMethodException rejected){/* stale contract: rescan, then validate again */}
                    // ClassNotFoundException / LinkageError propagate for deferred owner handling;
                    // never choose a different group simply because its classes happen to be ready.
                }
            }
        }
        cache.erase(scope,key);
        DexRoleResolver.Result resolved;
        try(DexCore session=new DexCore(backend,project.apk(),maxMillis)){
            resolved=session.resolveRoles(contract.roles(),contract.perRoleLimit(),contract.groupMargin(),contract.maxNodes(),relationship);
        }
        if(resolved.status()!=DexRoleResolver.Status.MATCHED)return new Discovery(Source.SCAN,resolved,Collections.emptyMap());
        Map<String,Method> verified=DexRoleResolver.materializeRoles(resolved,project.loader(),memberValid,groupValid);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException("role discovery interrupted");
        try{
            String encoded=encode(resolved);
            if(encoded.length()<=2048)cache.write(scope,key,identity,encoded);
        }catch(IOException|RuntimeException ignored){/* Cache failure must not break validated discovery. */}
        return new Discovery(Source.SCAN,resolved,verified);
    }
    /** Reuse the existing bounded, atomic cache format with a separate namespace.
     * Large groups simply skip caching rather than weakening existing limits. */
    private static String encode(DexRoleResolver.Result result)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(result.members().size());
            for(var member:result.members().entrySet()){
                out.writeUTF(member.getKey());out.writeUTF(member.getValue().descriptor());
                int mask=0;for(var feature:member.getValue().evidence())mask|=1<<feature.ordinal();
                out.writeInt(mask);
            }
        }
        return "G1:"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }
    private static List<DexRoleResolver.Role> decode(String encoded,Contract c){
        if(!encoded.startsWith("G1:")||encoded.length()>2048)return null;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(encoded.substring(3))))){
            if(in.readInt()!=c.roles().size())return null;
            List<DexRoleResolver.Role> out=new ArrayList<>();
            DexMatcher.Feature[] features=DexMatcher.Feature.values();
            for(var role:c.roles()){
                if(!role.id().equals(in.readUTF()))return null;
                String descriptor=in.readUTF();int mask=in.readInt();
                if((mask>>>features.length)!=0)return null;
                Set<DexMatcher.Feature> evidence=EnumSet.noneOf(DexMatcher.Feature.class);
                for(var feature:features)if((mask&(1<<feature.ordinal()))!=0)evidence.add(feature);
                out.add(new DexRoleResolver.Role(role.id(),role.policy(),
                    Collections.singletonList(new DexMatcher.Candidate(descriptor,evidence))));
            }
            return in.read()==-1?out:null;
        }catch(IOException|RuntimeException bad){return null;}
    }
}
