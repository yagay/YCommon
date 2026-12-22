package com.yagay.common.services;

import android.content.Context;
import android.content.pm.PackageManager;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityManager;
import java.util.Objects;
import java.util.function.Predicate;

/** Capability probes perform no privileged action. Execution always stays in the existing app-owned backend. */
public final class YAndroidPrivilegeAdapters {
    private YAndroidPrivilegeAdapters(){}
    public static boolean ownAccessibilityEnabled(Context context){
        AccessibilityManager manager=context.getSystemService(AccessibilityManager.class);
        if(manager==null)return false;
        for(AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            var service=info.getResolveInfo();if(service!=null&&service.serviceInfo!=null&&context.getPackageName().equals(service.serviceInfo.packageName))return true;
        }
        return false;
    }
    public static boolean androidPermission(Context context,String permission){return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    /** Adapter uses explicit operation allowlist and caller-provided authorized backend. No arbitrary shell or accessibility commands. */
    public static PrivilegeCoordinator.Adapter adapter(PrivilegeCoordinator.Mode mode,Predicate<PrivilegeCoordinator.Request> supported,
        Predicate<PrivilegeCoordinator.Request> authorized,java.util.function.Function<PrivilegeCoordinator.Request,PrivilegeCoordinator.Result> backend){
        Objects.requireNonNull(mode);Objects.requireNonNull(supported);Objects.requireNonNull(authorized);Objects.requireNonNull(backend);
        return new PrivilegeCoordinator.Adapter(){
            public PrivilegeCoordinator.Mode mode(){return mode;}
            public PrivilegeCoordinator.State check(PrivilegeCoordinator.Request q){
                if(!supported.test(q))return PrivilegeCoordinator.State.UNAVAILABLE;
                return authorized.test(q)?PrivilegeCoordinator.State.AVAILABLE:PrivilegeCoordinator.State.DENIED;
            }
            public PrivilegeCoordinator.Result execute(PrivilegeCoordinator.Request q){
                if(check(q)!=PrivilegeCoordinator.State.AVAILABLE)return new PrivilegeCoordinator.Result(mode,PrivilegeCoordinator.State.DENIED,false,"not_authorized");
                return backend.apply(q);
            }
        };
    }
    /** Optional Shizuku probe. No permission request or command execution. */
    public static PrivilegeCoordinator.State shizuku(ClassLoader loader){
        try{
            Class<?> api=Class.forName("rikka.shizuku.Shizuku",false,loader);
            if(!Boolean.TRUE.equals(api.getMethod("pingBinder").invoke(null)))return PrivilegeCoordinator.State.UNAVAILABLE;
            return Integer.valueOf(PackageManager.PERMISSION_GRANTED).equals(api.getMethod("checkSelfPermission").invoke(null))
                ?PrivilegeCoordinator.State.AVAILABLE:PrivilegeCoordinator.State.DENIED;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return PrivilegeCoordinator.State.UNAVAILABLE;}
    }
    /** LSPosed evidence must come from the injected module, not an installed manager package. */
    public static PrivilegeCoordinator.State lsposed(boolean frameworkConfirmed,boolean scopeAuthorized){
        return !frameworkConfirmed?PrivilegeCoordinator.State.UNAVAILABLE:scopeAuthorized?PrivilegeCoordinator.State.AVAILABLE:PrivilegeCoordinator.State.DENIED;
    }

}
