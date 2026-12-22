package com.yagay.common.sdk.plugin;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Bundle;
import java.util.*;

/** Discovers installed APKs without loading their classes, granting privileges or starting services. */
public final class YPluginRegistry {
    public record Candidate(String id, String label, String packageName, String repository) {
        public Candidate {
            if (!YPluginProtocol.validId(id) || !YPluginProtocol.validPackage(packageName)
                    || label == null || label.trim().isEmpty() || label.length() > 80
                    || repository == null || (!repository.isEmpty() && !repository.matches("[A-Za-z0-9_.-]{1,100}")))
                throw new IllegalArgumentException("invalid catalog candidate");
        }
    }
    public record Plugin(Candidate candidate, boolean installed, String version, long versionCode,
                         YPluginProtocol.Support support, boolean sameSigner, ComponentName entry) {}
    private final Context context;
    private final PackageManager pm;
    public YPluginRegistry(Context context) {
        this.context = Objects.requireNonNull(context.getApplicationContext());
        pm = this.context.getPackageManager();
    }

    /** Automatic discovery of installed same-signed declared plugins. No fixed project catalog. */
    public List<Plugin> discover(){return discover(Collections.emptyList());}
    /** Public declaration inventory includes different-signature APKs. Private IPC remains
     * signature-checked; explicit user launch is independent of signing identity. */
    public List<Plugin> discoverDeclared(){return discoverInternal(Collections.emptyList(),true);}

    /** Worker-thread operation. Known package catalog is explicit; unknown entries require the same signer. */
    public List<Plugin> discover(Collection<Candidate> catalog) {return discoverInternal(catalog,false);}
    private List<Plugin> discoverInternal(Collection<Candidate> catalog,boolean publicDeclarations) {
        Map<String, Candidate> candidates = new LinkedHashMap<>();
        for (Candidate c : catalog) {
            if (candidates.putIfAbsent(c.packageName(), c) != null) throw new IllegalArgumentException("duplicate package");
        }
        Map<String,List<ResolveInfo>> declared = new HashMap<>();
        for (ResolveInfo result : pm.queryIntentActivities(new Intent(YPluginProtocol.ENTRY), PackageManager.GET_META_DATA)) {
            ActivityInfo a = result.activityInfo;
            if (a == null || !a.enabled || !a.exported || a.applicationInfo == null || !a.applicationInfo.enabled
                    || a.packageName.equals(context.getPackageName())) continue;
            if (!publicDeclarations && !candidates.containsKey(a.packageName) && !sameSigner(a.packageName)) continue;
            Bundle metadata = a.metaData;
            String id = metadata == null ? null : metadata.getString(YPluginProtocol.ID);
            if (!YPluginProtocol.validId(id)) continue;
            declared.computeIfAbsent(a.packageName, k -> new ArrayList<>()).add(result);
            if (!candidates.containsKey(a.packageName)) {
                String label = String.valueOf(result.loadLabel(pm));
                if (label.trim().isEmpty()) label = id;
                candidates.put(a.packageName, new Candidate(id, label.substring(0, Math.min(80, label.length())),
                        a.packageName, "")); // unknown plugin repository is not trusted; host must not link it
            }
        }
        List<Plugin> output = new ArrayList<>();
        for (Candidate c : candidates.values()) {
            try {
                PackageInfo pkg = pm.getPackageInfo(c.packageName(), 0);
                List<ResolveInfo> matches = declared.getOrDefault(c.packageName(), Collections.emptyList());
                int protocol = matches.size() == 1 ? matches.get(0).activityInfo.metaData.getInt(YPluginProtocol.PROTOCOL, 0) : 0;
                YPluginProtocol.Support support = YPluginProtocol.support(protocol, matches.size());
                ComponentName entry = null;
                if (support == YPluginProtocol.Support.COMPATIBLE && c.id().equals(matches.get(0).activityInfo.metaData.getString(YPluginProtocol.ID))) {
                    ActivityInfo a = matches.get(0).activityInfo;
                    entry = new ComponentName(a.packageName, a.name);
                } else {
                    if (support == YPluginProtocol.Support.COMPATIBLE) support = YPluginProtocol.Support.AMBIGUOUS;
                    Intent launch = pm.getLaunchIntentForPackage(c.packageName());
                    if (launch != null) entry = launch.getComponent();
                }
                String name = pkg.versionName == null ? "" : pkg.versionName;
                output.add(new Plugin(c,true,name.substring(0,Math.min(80,name.length())),pkg.getLongVersionCode(),support,sameSigner(c.packageName()),entry));
            } catch (PackageManager.NameNotFoundException e) {
                output.add(new Plugin(c,false,"",0,YPluginProtocol.Support.LEGACY,false,null));
            } catch (RuntimeException ignored) {
                // One malformed package cannot break discovery of the others.
                output.add(new Plugin(c,false,"",0,YPluginProtocol.Support.LEGACY,false,null));
            }
        }
        return Collections.unmodifiableList(output);
    }

    private boolean sameSigner(String pkg) {
        return pm.checkSignatures(context.getPackageName(),pkg) == PackageManager.SIGNATURE_MATCH;
    }

    /** Only invoke following an explicit user click. Revalidate exported entry at use time. */
    public Intent openIntent(Plugin plugin) throws PackageManager.NameNotFoundException {
        ComponentName entry = plugin.entry();
        if (!plugin.installed() || entry == null || !plugin.candidate().packageName().equals(entry.getPackageName()))
            throw new IllegalArgumentException("no available plugin entry");
        ActivityInfo info = pm.getActivityInfo(entry,0);
        if (!info.enabled || !info.exported || !info.applicationInfo.enabled)
            throw new IllegalArgumentException("disabled plugin entry");
        return new Intent(Intent.ACTION_MAIN).setComponent(entry).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Optional public repository declaration; never infer an owner from a package name. */
    public record Repository(String owner,String name){
        public Repository{
            if(owner==null||name==null||!owner.matches("[A-Za-z0-9-]{1,39}")||
                !name.matches("[A-Za-z0-9_.-]{1,100}")||name.equals(".")||name.equals(".."))
                throw new IllegalArgumentException("repository");
        }
        public String releases(){return "https://github.com/"+owner+"/"+name+"/releases";}
    }
    public Repository repository(Plugin plugin){
        if(!plugin.installed()||plugin.support()!=YPluginProtocol.Support.COMPATIBLE||plugin.entry()==null)return null;
        try{
            ActivityInfo info=pm.getActivityInfo(plugin.entry(),PackageManager.GET_META_DATA);
            if(!plugin.candidate().packageName().equals(info.packageName)||!info.enabled||!info.exported||info.metaData==null||
                !plugin.candidate().id().equals(info.metaData.getString(YPluginProtocol.ID)))return null;
            String value=info.metaData.getString(YPluginProtocol.REPOSITORY,"");
            String[] parts=value.split("/",-1);if(parts.length!=2)return null;
            return new Repository(parts[0],parts[1]);
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }

    /** Read optional declarations from the currently verified entry. Declarations are not runtime evidence. */
    public YPluginProtocol.Descriptor describe(Plugin plugin) {
        if(!plugin.installed()||plugin.support()!=YPluginProtocol.Support.COMPATIBLE||plugin.entry()==null)
            return YPluginProtocol.Descriptor.unknown();
        try {
            String pkg=plugin.candidate().packageName();
            ActivityInfo a=pm.getActivityInfo(plugin.entry(),PackageManager.GET_META_DATA);
            if(!pkg.equals(a.packageName)||!a.enabled||!a.exported||a.metaData==null||
                !plugin.candidate().id().equals(a.metaData.getString(YPluginProtocol.ID))||
                a.metaData.getInt(YPluginProtocol.PROTOCOL,0)!=YPluginProtocol.VERSION)
                return YPluginProtocol.Descriptor.unknown();
            return YPluginProtocol.descriptor(a.metaData.getString(YPluginProtocol.SDK_VERSION),a.metaData.getString(YPluginProtocol.CAPABILITIES));
        } catch(PackageManager.NameNotFoundException|RuntimeException invalid){return YPluginProtocol.Descriptor.unknown();}
    }

    public record SdkStatus(String state,long revision,int modules,String logState){}
    /** Explicit same-signed aggregate query. SDK state is separate from Hook evidence. */
    public SdkStatus readSdkStatus(Plugin plugin){
        String pkg=plugin.candidate().packageName();
        if(plugin.support()!=YPluginProtocol.Support.COMPATIBLE||!sameSigner(pkg))return new SdkStatus("UNKNOWN",0,0,"UNKNOWN");
        String authority=pkg+YPluginProtocol.STATUS_SUFFIX;
        ProviderInfo provider=pm.resolveContentProvider(authority,0);
        if(provider==null||!pkg.equals(provider.packageName)||!provider.exported)return new SdkStatus("UNKNOWN",0,0,"UNKNOWN");
        try{
            Bundle b=context.getContentResolver().call(Uri.parse("content://"+authority),YPluginProtocol.GET_SDK_STATUS,null,null);
            if(b!=null&&b.getInt("protocol")==YPluginProtocol.VERSION)return new SdkStatus(b.getString("sdkState","UNKNOWN"),Math.max(0,b.getLong("revision")),Math.max(0,b.getInt("modules")),b.getString("logState","UNKNOWN"));
        }catch(RuntimeException failure){}
        return new SdkStatus("UNKNOWN",0,0,"UNKNOWN");
    }
    public Intent integrationSettings(Plugin plugin){
        if(!plugin.installed())return null;
        ComponentName component=new ComponentName(plugin.candidate().packageName(),"com.yagay.common.sdk.plugin.YPluginSettingsActivity");
        try{ActivityInfo info=pm.getActivityInfo(component,0);if(info.exported&&info.enabled)return new Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
        catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        return null;
    }

    /** Explicit read only, worker thread. The target Application may start; never auto-probe at startup.
     * Verify both provider ownership and the current signing relationship, not merely its authority. */
    public YPluginProtocol.Status readStatus(Plugin plugin) {
        String pkg = plugin.candidate().packageName();
        if (plugin.support() != YPluginProtocol.Support.COMPATIBLE || !sameSigner(pkg))
            return YPluginProtocol.Status.unknown();
        String authority = pkg + YPluginProtocol.STATUS_SUFFIX;
        ProviderInfo provider = pm.resolveContentProvider(authority,0);
        if (provider == null || !pkg.equals(provider.packageName) || !provider.exported)
            return YPluginProtocol.Status.unknown();
        try {
            Bundle response = context.getContentResolver().call(Uri.parse("content://" + authority),YPluginProtocol.GET_STATUS,null,null);
            if (response == null || response.getInt("protocol",0) != YPluginProtocol.VERSION)
                return YPluginProtocol.Status.unknown();
            return new YPluginProtocol.Status(YPluginProtocol.Runtime.valueOf(response.getString("runtime","UNKNOWN")),
                response.getLong("observedAt",0),response.getInt("registered",0),response.getInt("observed",0),response.getInt("errors",0));
        } catch (RuntimeException failure) { return YPluginProtocol.Status.unknown(); }
    }
    /** Recent app-process observations, not a live-process guarantee. Null means unsupported/unavailable. */
    public YProcessStatusJournal.Summary readProcessStatus(Plugin plugin){
        String pkg=plugin.candidate().packageName();
        if(plugin.support()!=YPluginProtocol.Support.COMPATIBLE||!sameSigner(pkg))return null;
        String authority=pkg+YPluginProtocol.STATUS_SUFFIX;
        ProviderInfo provider=pm.resolveContentProvider(authority,0);
        if(provider==null||!pkg.equals(provider.packageName)||!provider.exported)return null;
        try{
            Bundle b=context.getContentResolver().call(Uri.parse("content://"+authority),YPluginProtocol.GET_PROCESS_STATUS,null,null);
            if(b==null||b.getInt("protocol")!=YPluginProtocol.VERSION||!b.containsKey("recent"))return null;
            var status=new YPluginProtocol.Status(YPluginProtocol.Runtime.valueOf(b.getString("runtime","UNKNOWN")),
                b.getLong("observedAt"),b.getInt("registered"),b.getInt("observed"),b.getInt("errors"));
            int recent=b.getInt("recent"),expired=b.getInt("expired"),unreadable=b.getInt("unreadable");
            if(recent<0||expired<0||unreadable<0||recent>64||expired>64||unreadable>64)return null;
            return new YProcessStatusJournal.Summary(recent,expired,unreadable,b.getBoolean("truncated"),status);
        }catch(RuntimeException failure){return null;}
    }

    /** Read-only planning for discovered plugins, with explicit host-owned dependency/conflict policy. */
    public record Requirements(int minApi,int maxApi,Set<String> requires,Set<String> conflicts){}
    public YPluginPlan.Result plan(Collection<Plugin> plugins,Map<String,Requirements> requirements,Set<String> enabled){
        if(plugins.size()>512||requirements.size()>512)throw new IllegalArgumentException("catalog limit");
        List<YPluginPlan.Entry> entries=new ArrayList<>();
        for(Plugin p:plugins){
            String id=p.candidate().id();
            Requirements r=requirements.getOrDefault(id,new Requirements(29,1000,Collections.emptySet(),Collections.emptySet()));
            entries.add(new YPluginPlan.Entry(id,p.installed(),p.support()==YPluginProtocol.Support.COMPATIBLE,
                p.installed()&&sameSigner(p.candidate().packageName()),r.minApi(),r.maxApi(),r.requires(),r.conflicts()));
        }
        return YPluginPlan.resolve(entries,enabled,android.os.Build.VERSION.SDK_INT);
    }

    /** Automatically plan discovered declarations. No project list; does not enable/start any APK. */
    public YPluginPlan.Result planDiscovered(){return planDiscovered(discover());}
    /** Plan a snapshot already collected by the manager, without a second package scan. */
    public YPluginPlan.Result planDiscovered(Collection<Plugin> plugins){
        if(plugins.size()>512)throw new IllegalArgumentException("catalog limit");
        List<YPluginPlan.Entry> entries=new ArrayList<>();
        Set<String> selected=new HashSet<>();
        for(Plugin plugin:plugins){
            String id=plugin.candidate().id();selected.add(id);
            boolean compatible=plugin.support()==YPluginProtocol.Support.COMPATIBLE;
            int min=29,max=1000;Set<String> requires=Collections.emptySet(),conflicts=Collections.emptySet();
            try{
                if(compatible&&plugin.entry()!=null){
                    var info=pm.getActivityInfo(plugin.entry(),PackageManager.GET_META_DATA);
                    min=Math.max(29,info.applicationInfo.minSdkVersion);
                    Bundle meta=info.metaData;
                    if(meta!=null){
                        min=Math.max(min,meta.getInt("com.yagay.ycommon.MIN_API",29));
                        max=meta.getInt("com.yagay.ycommon.MAX_API",1000);
                        requires=declarationIds(meta.getString("com.yagay.ycommon.REQUIRES",""));
                        conflicts=declarationIds(meta.getString("com.yagay.ycommon.CONFLICTS",""));
                    }
                    if(max<min||max>1000||min>1000)throw new IllegalArgumentException("API range");
                }
            }catch(PackageManager.NameNotFoundException|RuntimeException invalid){compatible=false;min=29;max=1000;requires=Collections.emptySet();conflicts=Collections.emptySet();}
            entries.add(new YPluginPlan.Entry(id,plugin.installed(),compatible,plugin.installed()&&sameSigner(plugin.candidate().packageName()),min,max,requires,conflicts));
        }
        return YPluginPlan.resolve(entries,selected,android.os.Build.VERSION.SDK_INT);
    }
    private static Set<String> declarationIds(String raw){
        if(raw.isEmpty())return Collections.emptySet();
        if(raw.length()>4096)throw new IllegalArgumentException("requirements limit");
        Set<String> ids=new TreeSet<>();
        for(String id:raw.split(",",-1))if(!YPluginProtocol.validId(id)||!ids.add(id)||ids.size()>64)throw new IllegalArgumentException("requirements");
        return ids;
    }

}
