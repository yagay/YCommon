package com.yagay.common.sdk.plugin.hosted;

import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.hook.StartupRecovery;
import dalvik.system.DexClassLoader;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;

/** Host-private store. Install never activates untrusted code. No target process or arbitrary path IPC. */
public final class YHostedPluginStore {
    public static final int API=2;
    private static final Set<String> CAPABILITIES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "target_process", "notification_listener", "documents", "background_work",
            "overlay", "root", "shizuku", "internet", "clipboard", "accessibility",
            "media_projection", "post_notifications", "package_query", "install_packages",
            "network_state", "host_events", "ocr")));
    public record Capability(String id, String purpose, boolean required) {}
    public record Descriptor(String id,String name,long versionCode,String version,String entry,int minAndroid,
                             List<Capability> capabilities, int pluginApi) {
        public Descriptor(String id,String name,long versionCode,String version,String entry,int minAndroid) {
            this(id,name,versionCode,version,entry,minAndroid,Collections.emptyList(),1);
        }
    }
    public record State(Descriptor descriptor,boolean enabled,String status) {}
    private record Running(YHostedPlugin plugin, YHostedPluginAccess access, AutoCloseable lifetime,File dex,YHostedPluginResources resources,List<YHostedHookRule> rules) {}
    private final Context app;
    private final YCommon common;
    private final File root;
    private final String sdkVersion;
    private final android.content.SharedPreferences prefs;
    private record CachedDescriptor(long modified,long size,Descriptor descriptor) {}
    private final Map<String,Running> running=new HashMap<>();
    private static final long MAX_TARGET_DEX_CACHE = 64L * 1024 * 1024;
    private final Map<String,byte[]> activeTargetDex=new HashMap<>();
    private long activeTargetDexBytes;
    private final Map<File,CachedDescriptor> descriptorCache=new HashMap<>();
    private final Set<String> uncertain=new HashSet<>();
    private final Map<String,String> failures=new HashMap<>();
    /** Called after install/start/stop/grant/uninstall/rollback state changes; keep callbacks fast. */
    public interface Listener { void onChanged(); }
    private final CopyOnWriteArrayList<Listener> listeners=new CopyOnWriteArrayList<>();
    private final ReentrantLock stateLock=new ReentrantLock();
    private int lockDepth;
    private boolean notifyPending;
    public void addListener(Listener listener){ if(listener!=null) listeners.addIfAbsent(listener); }
    public void removeListener(Listener listener){ if(listener!=null) listeners.remove(listener); }
    private void enter(){ stateLock.lock(); lockDepth++; }
    private void exit(boolean changed){
        lockDepth--;
        if(changed)notifyPending=true;
        boolean notify=false;
        if(lockDepth==0){notify=notifyPending;notifyPending=false;}
        stateLock.unlock();
        if(notify)notifyChanged();
    }
    private void notifyChanged(){
        for(Listener listener:listeners){
            try{listener.onChanged();}catch(RuntimeException|LinkageError ignored){}
        }
    }
    public YHostedPluginStore(Context context,YCommon sdk) { this(context,sdk,null); }
    /** Version-aware constructor for current hosted consumers. Version is pinned at host build time. */
    public YHostedPluginStore(Context context,YCommon sdk,String sdkVersion) {
        if(sdkVersion!=null)YHostedSdkVersion.compatible(sdkVersion,sdkVersion);
        this.sdkVersion=sdkVersion;
        app=context.getApplicationContext(); common=Objects.requireNonNull(sdk);
        root=new File(app.getFilesDir(),"hosted-plugins-v1");
        if(!root.isDirectory()&&!root.mkdirs()) throw new IllegalStateException("plugin directory unavailable");
        prefs=app.getSharedPreferences("hosted-plugins-v1",Context.MODE_PRIVATE);
    }
    /** Remove leftover extracted DEX/resource directories from prior crashed/aborted runs.
     * Safe only when no plugin is active or uncertain in this process. */
    public int cleanupOrphans() {
        enter();
        try {
        if(!running.isEmpty()||!uncertain.isEmpty())return 0;
        File cache=app.getCodeCacheDir();
        File[] entries=cache==null?null:cache.listFiles();
        if(entries==null)return 0;
        int removed=0;
        for(File entry:entries){
            String name=entry.getName();
            if((entry.isFile()&&name.startsWith("hosted-")&&name.endsWith(".dex"))||
               (entry.isDirectory()&&name.startsWith("hosted-res-"))){
                try{
                    deleteRecursive(entry.toPath());
                    removed++;
                }catch(IOException ignored){}
            }
        }
        return removed;
        } finally { exit(false); }
    }
    private static void deleteRecursive(Path path)throws IOException{
        try(var files=Files.walk(path)){
            for(Path file:files.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(file);
        }
    }
    private Collection<PublicKey> trust() throws Exception {
        var info=app.getPackageManager().getPackageInfo(app.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
        List<PublicKey> keys=new ArrayList<>();
        for(var signer:Objects.requireNonNull(info.signingInfo).getApkContentsSigners())
            keys.add(CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(signer.toByteArray())).getPublicKey());
        return keys;
    }
    private Descriptor describe(YHostedBundle.Verified bundle) throws Exception {
        JSONObject j=new JSONObject(new String(bundle.manifest(),StandardCharsets.UTF_8));
        String id=j.getString("id"), name=j.getString("name"), version=j.getString("version"), entry=j.getString("entry");
        long code=j.getLong("versionCode"); int min=j.getInt("minAndroid"), api=j.getInt("pluginApi");
        if(!YPluginProtocol.validId(id)||name.trim().isEmpty()||name.length()>100||version.length()>64||code<1||
            (api<1||api>API)||min<29||min>Build.VERSION.SDK_INT||
            !entry.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")||
            entry.startsWith("com.yagay.common.")||entry.startsWith("android.")||entry.startsWith("java."))
            throw new IOException("incompatible plugin descriptor");
        if(sdkVersion!=null&&(!j.has("sdkVersion")||!YHostedSdkVersion.compatible(sdkVersion,j.getString("sdkVersion"))))
            throw new IOException("host SDK upgrade required");
        var capabilities = new ArrayList<Capability>();
        var seen = new HashSet<String>();
        if (api==API) {
            var declared = j.getJSONArray("capabilities");
            if (declared.length() > 24) throw new IOException("capability limit");
            for (int i = 0; i < declared.length(); i++) {
                var item = declared.getJSONObject(i);
                String capability = item.getString("id");
                String purpose = item.getString("purpose").trim();
                if (!CAPABILITIES.contains(capability)
                        || !seen.add(capability) || purpose.isEmpty() || purpose.length() > 240)
                    throw new IOException("invalid capability declaration");
                capabilities.add(new Capability(capability, purpose, item.getBoolean("required")));
            }
        }
        return new Descriptor(id,name,code,version,entry,min,Collections.unmodifiableList(capabilities),api);
    }
    private File archive(String id) {
        if(!YPluginProtocol.validId(id))throw new IllegalArgumentException("plugin id");
        return new File(root,id+".yplugin");
    }
    private File backup(String id){archive(id);return new File(root,id+".previous");}
    private StartupRecovery recovery(String id){archive(id);return new StartupRecovery(new File(root,id+".startup"),2);}
    public boolean canRollback(String id){enter();try{return !uncertain.contains(id)&&backup(id).isFile();}finally{exit(false);}}
    private YHostedBundle.Verified verified(File f) throws Exception {return YHostedBundle.verify(f,trust());}
    private Descriptor descriptor(File f) throws Exception {return describe(verified(f));}
    private Descriptor cachedDescriptor(File file) throws Exception {
        long modified=file.lastModified(),size=file.length();
        CachedDescriptor hit=descriptorCache.get(file);
        if(hit!=null&&hit.modified()==modified&&hit.size()==size)return hit.descriptor();
        Descriptor d=descriptor(file);
        descriptorCache.put(file,new CachedDescriptor(modified,size,d));
        return d;
    }
    public List<State> list() {
        enter();
        try {
        List<State> result=new ArrayList<>();
        File[] all=root.listFiles((dir,name)->name.endsWith(".yplugin"));
        Set<File> present=new HashSet<>();
        if(all!=null)for(File file:all){
            present.add(file);
            try{
                Descriptor d=cachedDescriptor(file);
                if(!file.equals(archive(d.id()))) continue;
                boolean active=running.containsKey(d.id());
                result.add(new State(d,active,uncertain.contains(d.id())?"restart_required":active?"active":d.pluginApi()<API?"legacy_update_required":failures.getOrDefault(d.id(),"disabled")));
            }catch(Exception e){descriptorCache.remove(file);common.log(5,"hosted.catalog.rejected",null);}
        }
        descriptorCache.keySet().retainAll(present);
        result.sort(Comparator.comparing(s->s.descriptor().id()));return Collections.unmodifiableList(result);
        } finally { exit(false); }
    }
    public Descriptor install(Uri source) throws Exception {
        enter();
        File staged=null;
        try {
            if(!"content".equals(source.getScheme()))throw new IOException("select a document");
            staged=File.createTempFile("stage-", ".tmp",root);
            try(InputStream in=Objects.requireNonNull(app.getContentResolver().openInputStream(source));
                FileOutputStream out=new FileOutputStream(staged)) {
                byte[] bytes=new byte[8192]; int count=0,n;
                while((n=in.read(bytes))!=-1){if((count+=n)>YHostedBundle.MAX_ARCHIVE)throw new IOException("package too large");out.write(bytes,0,n);}
                out.getFD().sync();
            }
            Descriptor next=descriptor(staged);
            File target=archive(next.id());
            if(uncertain.contains(next.id()))throw new IOException("restart required");
            Descriptor previousDescriptor = target.exists() ? descriptor(target) : null;
            if(previousDescriptor!=null&&next.versionCode()<=previousDescriptor.versionCode())throw new IOException("version must increase");
            // Stop before replacing; any uncertain release prevents replacing a live generation.
            stop(next.id());
            if(uncertain.contains(next.id()))throw new IOException("restart required");
            if(!prefs.edit().putBoolean(next.id(),false).commit())throw new IOException("activation state not saved");
            if(target.isFile()){
                File previous=File.createTempFile("previous-",".tmp",root);
                try{
                    Files.copy(target.toPath(),previous.toPath(),StandardCopyOption.REPLACE_EXISTING);
                    descriptor(previous);
                    Files.move(previous.toPath(),backup(next.id()).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                }finally{previous.delete();}
            }
            retainCompatibleGrants(previousDescriptor,next);
            Files.move(staged.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            descriptorCache.remove(target);
            failures.remove(next.id());common.log(4,"hosted.installed "+next.id(),null);return next;
        }finally{if(staged!=null)staged.delete();exit(true);}
    }
    private static String grantKey(String id) { return "grant:" + id; }

    public Set<String> grantedCapabilities(String id) {
        enter();
        try {
            archive(id);
            return Collections.unmodifiableSet(new HashSet<>(prefs.getStringSet(grantKey(id), Collections.emptySet())));
        } finally { exit(false); }
    }

    public void setCapabilityGranted(String id, String capability, boolean granted) throws Exception {
        enter();
        try {
            Descriptor current = descriptor(archive(id));
            if (!id.equals(current.id()) || current.capabilities().stream().noneMatch(c -> c.id().equals(capability)))
                throw new IOException("capability not declared");
            var grants = new HashSet<>(grantedCapabilities(id));
            if (!(granted ? grants.add(capability) : grants.remove(capability))) return;
            if (!prefs.edit().putStringSet(grantKey(id), grants).commit())
                throw new IOException("capability state not saved");
            Running active = running.get(id);
            if (active != null) {
                active.access().update(grants);
                if (!"target_process".equals(capability)) {
                    stop(id);
                    if (current.capabilities().stream().noneMatch(c -> c.required() && !grants.contains(c.id())))
                        startInternal(id, false);
                }
            }
        } finally { exit(true); }
    }

    private void retainCompatibleGrants(Descriptor previous, Descriptor next) throws IOException {
        var grants = new HashSet<>(grantedCapabilities(next.id()));
        grants.removeIf(id -> previous == null || previous.capabilities().stream().noneMatch(c ->
                c.id().equals(id) && next.capabilities().contains(c)));
        if (!prefs.edit().putStringSet(grantKey(next.id()), grants).commit())
            throw new IOException("capability state not saved");
    }

    public void start(String id) throws Exception {
        enter();
        try { startInternal(id,true); } finally { exit(true); }
    }
    private void startInternal(String id,boolean manual) throws Exception {
        if(running.containsKey(id))return;
        if(uncertain.contains(id))throw new IOException("restart required");
        File source=archive(id);var bundle=verified(source);var d=describe(bundle);
        if(!id.equals(d.id()))throw new IOException("plugin identity mismatch");
        if (d.pluginApi() < API) throw new IOException("plugin update required for permission management");
        Set<String> grants = grantedCapabilities(id);
        if (d.capabilities().stream().anyMatch(c -> c.required() && !grants.contains(c.id())))
            throw new IOException("required plugin capability must be granted");
        StartupRecovery recovery=recovery(id);
        if(manual)recovery.resetAfterConfirmation(true);
        StartupRecovery.Evidence evidence=recovery.begin();
        if(evidence.safeModeSuggested()){
            prefs.edit().putBoolean(id,false).commit();
            failures.put(id,"startup_interrupted");
            recovery.startupConfirmed();
            common.log(5,"hosted.startup_interrupted "+id,null);
            return;
        }
        recovery.beforeFeature(id);
        File dex=File.createTempFile("hosted-"+id+"-",".dex",app.getCodeCacheDir());
        YHostedPluginResources resources=null;
        var access = new YHostedPluginAccess(id, grants);
        try {
            resources=YHostedPluginResources.unpack(app,bundle.extras());
            try(FileOutputStream out=new FileOutputStream(dex)){
                out.write(bundle.dex());out.getFD().sync();
            }
            if(!dex.setReadOnly())throw new IOException("cannot mark DEX read-only");
            DexClassLoader loader=new DexClassLoader(dex.getAbsolutePath(),app.getCodeCacheDir().getAbsolutePath(),resources.nativePath(),YHostedPlugin.class.getClassLoader());
            Class<?> clazz=Class.forName(d.entry(),false,loader);
            if(clazz.getClassLoader()!=loader||!YHostedPlugin.class.isAssignableFrom(clazz))throw new IOException("invalid entry class");
            YHostedPlugin plugin=(YHostedPlugin)clazz.getDeclaredConstructor().newInstance();
            List<YHostedHookRule> rules=new ArrayList<>(Objects.requireNonNull(plugin.hookRules()));
            if(rules.size()>64||rules.contains(null))throw new IOException("hook rule limit");
            plugin.bindResources(resources);
            AutoCloseable lifetime=Objects.requireNonNull(plugin.start(app,common,access));
            running.put(id,new Running(plugin,access,lifetime,dex,resources,Collections.unmodifiableList(rules)));
            failures.remove(id);
            if(!prefs.edit().putBoolean(id,true).commit()){stop(id);throw new IOException("activation state not saved");}
            recovery.startupConfirmed();
            common.log(4,"hosted.started "+id,null);
        }catch(Exception|LinkageError e){
            // A partially started plugin is never retried in the same process; still attempt all cleanup.
            Exception failure=e instanceof Exception?(Exception)e:new IOException("plugin startup failed",e);
            try{access.close();}catch(Exception|LinkageError cleanup){failure.addSuppressed(cleanup);}
            Running partial=running.remove(id);
            if(partial!=null)try{partial.lifetime().close();}catch(Exception|LinkageError cleanup){failure.addSuppressed(cleanup);}
            failures.put(id,"start_failed");uncertain.add(id);prefs.edit().putBoolean(id,false).commit();
            common.log(6,"hosted.start_failed "+id,null);
            throw failure instanceof IOException?(IOException)failure:new IOException("plugin startup failed",failure);
        }finally{
            if(!running.containsKey(id)){
                try{dex.delete();}catch(RuntimeException ignored){}
                if(resources!=null)try{resources.close();}catch(Exception|LinkageError ignored){}
            }
        }
    }
    public void stop(String id) throws Exception {
        enter();
        try {
            if(uncertain.contains(id))throw new IOException("restart required");
            if(!prefs.edit().putBoolean(id,false).commit())throw new IOException("activation state not saved");
            Running o=running.remove(id);
            byte[] cached=activeTargetDex.remove(id);
            if(cached!=null)activeTargetDexBytes=Math.max(0,activeTargetDexBytes-cached.length);
            if(o!=null){
                Exception failure=null;
                try{o.access().close();}catch(Exception|LinkageError e){failure=appendCleanup(failure,e);}
                try{o.lifetime().close();}catch(Exception|LinkageError e){failure=appendCleanup(failure,e);}
                try{o.resources().close();}catch(Exception|LinkageError e){failure=appendCleanup(failure,e);}
                try{Files.deleteIfExists(o.dex().toPath());}catch(Exception|LinkageError e){failure=appendCleanup(failure,e);}
                if(failure!=null){uncertain.add(id);common.log(6,"hosted.release_uncertain "+id,null);throw new IOException("restart required",failure);}
            }
        } finally {
            exit(true);
        }
    }
    private static Exception appendCleanup(Exception failure,Throwable error){
        if(failure==null)return error instanceof Exception?(Exception)error:new IOException("release failed",error);
        failure.addSuppressed(error);return failure;
    }
    public void uninstall(String id) throws Exception {
        enter();
        try {
            stop(id);
            File file=archive(id);
            descriptorCache.remove(file);
            Files.deleteIfExists(file.toPath());
            Files.deleteIfExists(backup(id).toPath());
            Files.deleteIfExists(new File(root,id+".startup").toPath());
            if (!prefs.edit().remove(id).remove(grantKey(id)).commit())
                throw new IOException("plugin state not removed");
            failures.remove(id);
        } finally {
            exit(true);
        }
    }
    /** Restore only previously enabled, verified packages, on the same serialized worker as install. */
    public void restoreEnabled(){
        enter();
        try {
            for(State state:list())if(prefs.getBoolean(state.descriptor().id(),false)){
                String id=state.descriptor().id();
                try{startInternal(id,false);}
                catch(Exception|LinkageError failed){common.log(5,"hosted.restore_failed "+id,null);}
            }
        } finally {
            exit(true);
        }
    }
    /** Explicit downgrade to the last verified installed package. Leaves it disabled for review. */
    public Descriptor rollback(String id)throws Exception{
        enter();
        try {
            File previous=backup(id);
            Descriptor old=descriptor(previous);
            if(!id.equals(old.id()))throw new IOException("rollback identity mismatch");
            stop(id);
            File target=archive(id);
            retainCompatibleGrants(descriptor(target),old);
            Files.move(previous.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            descriptorCache.remove(target);
            failures.remove(id);common.log(4,"hosted.rollback "+id,null);return old;
        } finally {
            exit(true);
        }
    }
    public Map<String,List<YHostedHookRule>> hookRules(){
        enter();
        try {
            Map<String,List<YHostedHookRule>> out=new TreeMap<>();
            running.forEach((id,r)->{if(grantedCapabilities(id).contains("target_process"))out.put(id,r.rules());});
            return Collections.unmodifiableMap(out);
        } finally { exit(false); }
    }
    /** Export only active, verified immutable generations through the host's framework service. */
    public List<YHostedTargetPayload> targetPayloads() {
        enter();
        try {
        List<YHostedTargetPayload> out=new ArrayList<>();int total=0;
        for(var e:running.entrySet()){
            if(!grantedCapabilities(e.getKey()).contains("target_process"))continue;
            List<YHostedTargetSpec> targets=new ArrayList<>(e.getValue().plugin().targetHooks());
            if(targets.isEmpty())continue;
            try{
                byte[] dex=activeTargetDex.get(e.getKey());
                if(dex==null){
                    long dexSize=e.getValue().dex().length();
                    dex=Files.readAllBytes(e.getValue().dex().toPath());
                    if(dexSize>0&&activeTargetDexBytes+dexSize<=MAX_TARGET_DEX_CACHE){
                        activeTargetDex.put(e.getKey(),dex);activeTargetDexBytes+=dexSize;
                    }
                }
                Map<String,byte[]> libraries=e.getValue().resources().nativeLibraries();
                long bytes=dex.length;
                for(byte[] library:libraries.values())bytes+=library.length;
                if((total+=bytes)>64*1024*1024)throw new IOException("combined target payload limit");
                out.add(new YHostedTargetPayload(e.getKey(),dex,targets,libraries));
            }catch(IOException error){throw new IllegalStateException("active payload unavailable",error);}
        }
        return Collections.unmodifiableList(out);
        } finally { exit(false); }
    }
    /** Return the active plugin for a Compose page host; null when not active. Call on the UI thread. */
    public YHostedPlugin plugin(String id) {
        enter();
        try {
            Running r=running.get(id);
            return r==null?null:r.plugin();
        } finally { exit(false); }
    }

    /** Return the capability-scoped access handle for the active plugin generation. */
    public YHostedPluginAccess access(String id) {
        enter();
        try {
            Running r=running.get(id);
            return r==null?null:r.access();
        } finally { exit(false); }
    }
}
