package com.yagay.common.sdk.plugin;

import android.app.Application;
import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.*;
import com.yagay.common.sdk.*;
import com.yagay.common.sdk.locale.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** App process integration. No injected target startup, privilege prompts or automatic business jobs. */
public final class YPluginRuntime {
    private static final AtomicBoolean STARTED=new AtomicBoolean(), REFRESHING=new AtomicBoolean();
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ycommon-integration");t.setDaemon(true);return t;});
    private static final String PREFS="ycommon_integration_v1";
    private YPluginRuntime(){}
    public static boolean supported(){return Build.VERSION.SDK_INT>=29;}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    public static boolean managesLanguage(Context c){return prefs(c).getBoolean("manage_language",false);}
    public static void setManagesLanguage(Context c,boolean enabled){prefs(c).edit().putBoolean("manage_language",enabled).apply();}
    public static Context wrap(Context base){
        return supported()&&Build.VERSION.SDK_INT<33&&managesLanguage(base)?new YLocaleManager(base).wrap(base):base;
    }
    public static void start(Application app){ start(app,null); }
    /** Explicit Application initializer may supply existing SDK modules before deferred provider startup. */
    public static void start(Application app,YCommon.Options options){
        if(!supported()||!app.getPackageName().equals(Application.getProcessName())||!STARTED.compareAndSet(false,true))return;
        try {
            try{YCommonAndroid.get();}catch(IllegalStateException noRuntime){
                YCommonAndroid.init(app,options!=null?options:new YCommon.Options(projectId(app)).discoverModules(app.getClassLoader()));
            }
            YCommonAndroid.get().log(4,"integration.initialized",null);
        }catch(RuntimeException|LinkageError failure){STARTED.set(false);android.util.Log.w("YCommon","Integration initialization unavailable",failure);return;}
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle s){}
            public void onActivityStarted(Activity a){}
            public void onActivityResumed(Activity a){refresh(app);}
            public void onActivityPaused(Activity a){}
            public void onActivityStopped(Activity a){}
            public void onActivitySaveInstanceState(Activity a,Bundle b){}
            public void onActivityDestroyed(Activity a){}
        });
        refresh(app);
    }
    private static String projectId(Application app){
        try{
            var info=app.getPackageManager().getApplicationInfo(app.getPackageName(),android.content.pm.PackageManager.GET_META_DATA);
            String id=info.metaData==null?null:info.metaData.getString("com.yagay.ycommon.PROJECT_ID");
            if(YPluginProtocol.validId(id))return id;
        }catch(Exception ignored){}
        return app.getPackageName().length()<=100?app.getPackageName():"integration";
    }
    /** Pull only when explicit language management is enabled. No host-side unsolicited push. */
    public static void refresh(Context context){
        if(!supported()||!managesLanguage(context)||!REFRESHING.compareAndSet(false,true))return;
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            try{
                YLocaleBridge.refresh(app);
                if(Build.VERSION.SDK_INT>=33)new Handler(Looper.getMainLooper()).post(()->applyLocale(app));
            }catch(RuntimeException|LinkageError ignored){}finally{REFRESHING.set(false);}
        });
    }
    private static void applyLocale(Context app){
        if(Build.VERSION.SDK_INT<33||!managesLanguage(app))return;
        try{
            LocaleManager manager=app.getSystemService(LocaleManager.class);
            String choice=new YLocaleManager(app).effectiveChoice();
            LocaleList locales=YLocalePolicy.SYSTEM.equals(choice)?LocaleList.getEmptyLocaleList():LocaleList.forLanguageTags(choice);
            if(manager!=null&&!locales.equals(manager.getApplicationLocales()))manager.setApplicationLocales(locales);
        }catch(RuntimeException ignored){}
    }
}
