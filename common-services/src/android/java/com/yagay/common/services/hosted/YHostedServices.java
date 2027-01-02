package com.yagay.common.services.hosted;

import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.plugin.hosted.YHostedPluginAccess;
import java.util.function.Consumer;
import com.yagay.common.sdk.config.YAndroidConfig;
import com.yagay.common.sdk.config.YConfigStore;
import com.yagay.common.sdk.events.YEventBus;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.services.*;
import com.yagay.hook.CommonRootCommand;
import java.io.*;
import java.util.*;

/** Stable, published process-local host services. All operations run under the host UID.
 * These are trusted plugin APIs, not a sandbox; no permission is requested automatically. */
public interface YHostedServices {
    record PermissionState(String root,PrivilegeCoordinator.State shizuku,boolean accessibility,boolean accessibilityConnected,
                           boolean overlay,boolean notifications,boolean notificationListener,boolean internet,
                           boolean clipboard,boolean mediaProjection,boolean postNotifications,boolean packageQuery,
                           boolean installPackages,boolean networkState){}
    PermissionState permissions();
    default boolean notificationListenerAuthorized(){return false;}
    default YHostedDocumentBroker documents(){throw new UnsupportedOperationException("document broker unavailable");}
    default YHostedNotificationFeed notificationFeed(){throw new UnsupportedOperationException("notification feed unavailable");}
    boolean probeRootExplicitly();
    boolean requestShizukuExplicitly(int requestCode);
    Intent settings(String capability);
    /** Open the host-owned system settings page for a capability; never requests a permission automatically. */
    default boolean openSettings(Context context, String capability) {
        if (context == null) return false;
        try {
            Intent intent = settings(capability);
            if (intent == null) return false;
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }
    YConfigStore config(String owner,Map<String,?> schema)throws IOException;
    YScopedDiskCache cache(String owner,long maxBytes,int maxEntries)throws IOException;
    YHttpClient http(Collection<String> allowedHosts,int connectMillis,int readMillis,int maxBytes);
    /** Shared streaming transport. Consumers own their individual calls, not the dispatcher. */
    default okhttp3.OkHttpClient streamingHttp(){throw new UnsupportedOperationException("streaming HTTP unavailable");}
    YOverlayController overlay(int width,int height);
    PrivilegeCoordinator privilege();
    YEventBus events();

    default AutoCloseable requestTree(Consumer<YHostedDocumentBroker.Selection> callback) {
        return documents().requestTree(callback);
    }

    default AutoCloseable subscribeNotifications(Collection<String> packages, boolean allApps, boolean content,
                                                 Consumer<YHostedNotificationFeed.Entry> callback) {
        return notificationFeed().subscribe(packages,allApps,content,callback);
    }

    default YHostedDocumentTree openTree(Context context, Uri tree) {
        return new YHostedDocumentTree(context, tree);
    }

    default CommonRootCommand.Result runRoot(String command, int timeout, int limit, boolean tail) {
        throw new SecurityException("Plugin root access denied");
    }

    default CommonRootCommand.Result stopPackage(String pkg, Set<String> allowed, boolean confirmed) {
        throw new SecurityException("Plugin root access denied");
    }

    default boolean capabilityGranted(String capability) { return false; }
    default YHostedFileService files(YHostedDocumentTree tree) { return new YHostedFileService(tree); }
    default YHostedTransferQueue transfers() { throw new UnsupportedOperationException("transfer queue unavailable"); }
    default YHostedDeviceService device() { return device(capability -> true); }
    default YHostedDeviceService device(java.util.function.Predicate<String> gate) { throw new UnsupportedOperationException("device services unavailable"); }
    default YHostedAccessibilityBridge accessibility() { return new YHostedAccessibilityBridge(capability -> true); }
    default YHostedShizuku.Result runShizuku(String command, int timeoutMillis, int maxBytes) {
        throw new SecurityException("Shizuku execution denied");
    }
    default YHostedWebDav webdav(okhttp3.OkHttpClient client, YHostedWebDav.Credentials credentials) {
        return new YHostedWebDav(client == null ? new okhttp3.OkHttpClient() : client, credentials);
    }
    default YHostedFtp ftp(String host, int port, YHostedFtp.Credentials credentials, boolean explicitTls) {
        return new YHostedFtp(host, port, credentials, explicitTls);
    }
    default YHostedSmb smb(String host, int port, YHostedSmb.Credentials credentials) {
        return new YHostedSmb(host, port, credentials);
    }
    default YHostedSftp sftp(String host, int port, YHostedSftp.Credentials credentials) {
        return new YHostedSftp(host, port, credentials);
    }
    default YHostedOcrEngine ocrEngine() { return null; }

    static YHostedServices forPlugin(YCommon common, YHostedPluginAccess access) {
        return new Scoped(common.services().require(YHostedServices.class), access);
    }

    final class Scoped implements YHostedServices {
        private final YHostedServices host;
        private final YHostedPluginAccess access;

        private Scoped(YHostedServices host, YHostedPluginAccess access) {
            this.host = host;
            this.access = Objects.requireNonNull(access);
        }

        public boolean capabilityGranted(String capability) { return access.granted(capability); }

        public PermissionState permissions() {
            var state = host.permissions();
            return new PermissionState(access.granted("root") ? state.root() : "denied",
                access.granted("shizuku") ? state.shizuku() : PrivilegeCoordinator.State.DENIED,
                access.granted("accessibility") && state.accessibility(),
                access.granted("accessibility") && state.accessibilityConnected(),
                access.granted("overlay") && state.overlay(),
                access.granted("post_notifications") && state.notifications(),
                access.granted("notification_listener") && state.notificationListener(),
                access.granted("internet") && state.internet(),
                access.granted("clipboard") && state.clipboard(),
                access.granted("media_projection") && state.mediaProjection(),
                access.granted("post_notifications") && state.postNotifications(),
                access.granted("package_query") && state.packageQuery(),
                access.granted("install_packages") && state.installPackages(),
                access.granted("network_state") && state.networkState());
        }

        public boolean notificationListenerAuthorized() {
            return access.granted("notification_listener") && host.notificationListenerAuthorized();
        }

        public AutoCloseable subscribeNotifications(Collection<String> packages, boolean allApps, boolean content,
                                                     Consumer<YHostedNotificationFeed.Entry> callback) {
            if (!notificationListenerAuthorized()) return () -> {};
            return access.own(host.subscribeNotifications(packages, allApps, content, entry -> {
                if (notificationListenerAuthorized()) callback.accept(entry);
            }));
        }

        public AutoCloseable requestTree(Consumer<YHostedDocumentBroker.Selection> callback) {
            access.require("documents");
            return access.own(host.requestTree(result -> {
                if (access.granted("documents")) callback.accept(result);
            }));
        }

        public YHostedDocumentTree openTree(Context context, Uri tree) {
            access.require("documents");
            return host.openTree(context, tree);
        }

        public CommonRootCommand.Result runRoot(String command, int timeout, int limit, boolean tail) {
            requireRoot();
            return CommonRootCommand.run(command, timeout, limit, tail);
        }

        public CommonRootCommand.Result stopPackage(String pkg, Set<String> allowed, boolean confirmed) {
            requireRoot();
            return CommonRootCommand.stopPackage(pkg,allowed,confirmed);
        }

        private void requireRoot() {
            if (!"authorized".equals(permissions().root())) throw new SecurityException("Plugin root access denied");
        }

        public boolean probeRootExplicitly() { return access.granted("root") && host.probeRootExplicitly(); }
        public boolean requestShizukuExplicitly(int code) { return access.granted("shizuku") && host.requestShizukuExplicitly(code); }
        public Intent settings(String capability) { return host.settings(capability); }
        private YConfigStore pluginConfig;
        private Map<String,?> pluginSchema;

        public synchronized YConfigStore config(String owner, Map<String,?> schema) throws IOException {
            checkOwner(owner);
            if (!(host instanceof Implementation impl)) return host.config(owner,schema);
            if (pluginConfig != null) {
                if (!pluginSchema.equals(schema)) throw new IllegalArgumentException("writer schema mismatch");
                return pluginConfig;
            }
            var writer=YAndroidConfig.hostedWriter(impl.app,Implementation.owner(owner),schema);
            var schemaSnapshot=Collections.unmodifiableMap(new LinkedHashMap<>(schema));
            access.own(writer::retireWriter);
            pluginSchema=schemaSnapshot;
            pluginConfig=writer;
            return writer;
        }
        public YScopedDiskCache cache(String owner,long bytes,int entries)throws IOException {
            checkOwner(owner);
            return host.cache(owner,bytes,entries);
        }
        private void checkOwner(String owner) {
            if (!access.pluginId().equals(owner)) throw new SecurityException("Plugin storage owner mismatch");
        }
        public YHttpClient http(Collection<String> hosts,int connect,int read,int max) {
            requireInternet();
            return host.http(hosts,connect,read,max);
        }
        public okhttp3.OkHttpClient streamingHttp() {
            requireInternet();
            return host.streamingHttp().newBuilder().addInterceptor(chain -> {
                if (!permissions().internet()) throw new IOException("Plugin Internet access denied");
                return chain.proceed(chain.request());
            }).build();
        }
        private void requireInternet() {
            if (!permissions().internet()) throw new SecurityException("Plugin Internet access denied");
        }
        public YOverlayController overlay(int width,int height) {
            if (!permissions().overlay()) throw new SecurityException("Plugin overlay access denied");
            return host.overlay(width,height);
        }
        public PrivilegeCoordinator privilege() { throw new SecurityException("Use an authorized host operation"); }
        public YEventBus events() {
            if (!access.granted("host_events"))
                throw new SecurityException("Plugin event access denied");
            return host.events();
        }
        public YHostedFileService files(YHostedDocumentTree tree) { access.require("documents"); return host.files(tree); }
        private YHostedTransferQueue pluginTransfers;
        public synchronized YHostedTransferQueue transfers() {
            requireInternet();
            if (pluginTransfers == null) {
                java.util.function.BooleanSupplier gate = () -> access.granted("internet");
                File journal = host instanceof Implementation impl ? impl.transferJournal(access.pluginId()) : null;
                okhttp3.OkHttpClient gated = host.streamingHttp().newBuilder().addInterceptor(chain -> {
                    if (!gate.getAsBoolean()) throw new IOException("Plugin Internet access denied");
                    return chain.proceed(chain.request());
                }).build();
                pluginTransfers = new YHostedTransferQueue(gated, gate, journal);
                access.own(pluginTransfers);
            }
            return pluginTransfers;
        }
        public YHostedDeviceService device() { return host.device(capability -> access.granted(capability)); }
        public YHostedDeviceService device(java.util.function.Predicate<String> gate) {
            return host.device(capability -> access.granted(capability) && gate.test(capability));
        }
        public YHostedAccessibilityBridge accessibility() {
            return new YHostedAccessibilityBridge(capability -> access.granted(capability));
        }
        public YHostedShizuku.Result runShizuku(String command, int timeoutMillis, int maxBytes) {
            if (!access.granted("shizuku")) throw new SecurityException("Plugin Shizuku access denied");
            return host.runShizuku(command, timeoutMillis, maxBytes);
        }
        public YHostedWebDav webdav(okhttp3.OkHttpClient client, YHostedWebDav.Credentials credentials) {
            requireInternet();
            return host.webdav(client, credentials);
        }
        public YHostedFtp ftp(String hostName, int port, YHostedFtp.Credentials credentials, boolean explicitTls) {
            requireInternet();
            return host.ftp(hostName, port, credentials, explicitTls);
        }
        public YHostedSmb smb(String hostName, int port, YHostedSmb.Credentials credentials) {
            requireInternet();
            return host.smb(hostName, port, credentials);
        }
        public YHostedSftp sftp(String hostName, int port, YHostedSftp.Credentials credentials) {
            requireInternet();
            return host.sftp(hostName, port, credentials);
        }
        public YHostedOcrEngine ocrEngine() { access.require("ocr"); return host.ocrEngine(); }
    }

    static YCommon.Module module(Context context){
        Context app=context.getApplicationContext();
        return new YCommon.Module(){
            public String id(){return "hosted-services";}
            public AutoCloseable start(YCommon runtime){
                var services=new Implementation(app);
                AutoCloseable registered=runtime.services().publish(id(),YHostedServices.class,services);
                return ()->{try{registered.close();}finally{
                    services.transferQueue.close();
                    services.events.close();services.notificationFeed.close();services.documents.close();
                    services.streamingHttp.dispatcher().executorService().shutdown();
                    services.streamingHttp.connectionPool().evictAll();
                }};
            }
        };
    }
    final class Implementation implements YHostedServices {
        private final Context app;
        private final okhttp3.OkHttpClient streamingHttp=new okhttp3.OkHttpClient.Builder().followSslRedirects(false).build();
        public okhttp3.OkHttpClient streamingHttp(){return streamingHttp;}
        private final YHostedDocumentBroker documents;
        private final PrivilegeCoordinator privileges=new PrivilegeCoordinator();
        private final YEventBus events=new YEventBus(256);
        private final YHostedNotificationFeed notificationFeed=new YHostedNotificationFeed();
        private final YHostedTransferQueue transferQueue;
        private volatile String root="unknown";
        private record CacheSlot(long bytes,int entries,YScopedDiskCache cache){}
        private final Map<String,CacheSlot> caches=new HashMap<>();
        Implementation(Context app){
            this.app=Objects.requireNonNull(app);
            this.documents=new YHostedDocumentBroker(app);
            this.transferQueue=new YHostedTransferQueue(streamingHttp, () -> true, new File(app.getFilesDir(), "ycommon-transfer-queue.tsv"));
        }
        File transferJournal(String pluginId) {
            return new File(app.getFilesDir(), "hosted-transfers-" + pluginId + ".tsv");
        }
        public PermissionState permissions(){
            boolean post=Build.VERSION.SDK_INT<33||YAndroidPrivilegeAdapters.androidPermission(app,"android.permission.POST_NOTIFICATIONS");
            boolean install=Build.VERSION.SDK_INT<26||app.getPackageManager().canRequestPackageInstalls();
            return new PermissionState(root,YAndroidPrivilegeAdapters.shizuku(app.getClassLoader()),
                YAndroidPrivilegeAdapters.ownAccessibilityEnabled(app),
                YHostedAccessibilityService.current()!=null && YHostedAccessibilityService.current().nodeAccessEnabled(),
                Settings.canDrawOverlays(app),post,notificationListenerAuthorized(),
                YAndroidPrivilegeAdapters.androidPermission(app,"android.permission.INTERNET"),
                true,true,post,true,install,true);
        }
        public YHostedDocumentBroker documents(){return documents;}
        public YHostedNotificationFeed notificationFeed(){return notificationFeed;}
        public boolean notificationListenerAuthorized(){
            var manager=app.getSystemService(android.app.NotificationManager.class);
            return manager!=null&&manager.isNotificationListenerAccessGranted(new ComponentName(app,YHostedNotificationService.class));
        }
        public boolean probeRootExplicitly(){
            boolean ok=CommonRootCommand.authorized();root=ok?"authorized":"unavailable_or_denied";return ok;
        }
        public boolean requestShizukuExplicitly(int code){
            try{
                Class<?> api=Class.forName("rikka.shizuku.Shizuku",false,app.getClassLoader());
                if(!Boolean.TRUE.equals(api.getMethod("pingBinder").invoke(null)))return false;
                if(Boolean.TRUE.equals(api.getMethod("isPreV11").invoke(null)))return false;
                if(YAndroidPrivilegeAdapters.shizuku(app.getClassLoader())==PrivilegeCoordinator.State.AVAILABLE)return true;
                if(Boolean.TRUE.equals(api.getMethod("shouldShowRequestPermissionRationale").invoke(null)))return false;
                api.getMethod("requestPermission",int.class).invoke(null,code);return true;
            }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return false;}
        }
        public Intent settings(String cap){
            switch(cap){
                case "overlay": return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+app.getPackageName()));
                case "accessibility": return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                case "notification_listener": return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                case "post_notifications": return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,app.getPackageName());
                case "install_packages": return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+app.getPackageName()));
                case "app": return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+app.getPackageName()));
                default:throw new IllegalArgumentException("unknown settings capability");
            }
        }
        private static String owner(String id){
            if(!YPluginProtocol.validId(id)||id.contains("..")||id.length()>48)throw new IllegalArgumentException("plugin owner");
            return "hosted."+id;
        }
        public YConfigStore config(String owner,Map<String,?> schema)throws IOException{return YAndroidConfig.writer(app,owner(owner),schema);}
        public synchronized YScopedDiskCache cache(String owner,long maxBytes,int maxEntries)throws IOException{
            String key=owner(owner);CacheSlot old=caches.get(key);
            if(old!=null){if(old.bytes()!=maxBytes||old.entries()!=maxEntries)throw new IllegalArgumentException("cache policy mismatch");return old.cache();}
            if(caches.size()>=64)throw new IllegalStateException("cache limit");
            YScopedDiskCache value=new YScopedDiskCache(new File(app.getCacheDir(),key),maxBytes,maxEntries);
            caches.put(key,new CacheSlot(maxBytes,maxEntries,value));return value;
        }
        public YHttpClient http(Collection<String> hosts,int connect,int read,int max){return new YHttpClient(hosts,connect,read,max);}
        public YOverlayController overlay(int width,int height){return new YOverlayController(app,width,height);}
        public PrivilegeCoordinator privilege(){return privileges;}
        public YEventBus events(){return events;}
        public YHostedFileService files(YHostedDocumentTree tree){return new YHostedFileService(tree);}
        public YHostedTransferQueue transfers(){return transferQueue;}
        public YHostedDeviceService device(java.util.function.Predicate<String> gate){return new YHostedDeviceService(app,gate);}
        public YHostedAccessibilityBridge accessibility(){return new YHostedAccessibilityBridge(capability->true);}
        public YHostedShizuku.Result runShizuku(String command,int timeoutMillis,int maxBytes){
            if(YAndroidPrivilegeAdapters.shizuku(app.getClassLoader())!=PrivilegeCoordinator.State.AVAILABLE)
                throw new SecurityException("Shizuku not authorized");
            return YHostedShizuku.exec(app.getClassLoader(),command,timeoutMillis,maxBytes);
        }
        public YHostedWebDav webdav(okhttp3.OkHttpClient client,YHostedWebDav.Credentials credentials){
            return new YHostedWebDav(client==null?streamingHttp:client,credentials);
        }
        public YHostedFtp ftp(String hostName,int port,YHostedFtp.Credentials credentials,boolean explicitTls){
            return new YHostedFtp(hostName,port,credentials,explicitTls);
        }
        public YHostedSmb smb(String hostName,int port,YHostedSmb.Credentials credentials){
            return new YHostedSmb(hostName,port,credentials);
        }
        public YHostedSftp sftp(String hostName,int port,YHostedSftp.Credentials credentials){
            return new YHostedSftp(hostName,port,credentials);
        }
    }
}
