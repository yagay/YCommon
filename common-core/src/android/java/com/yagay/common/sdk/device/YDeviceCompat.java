package com.yagay.common.sdk.device;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.Locale;

/** Lightweight device hints; do not enable privileges or infer ROM internals from the brand. */
public final class YDeviceCompat {
    public enum Family { ONEPLUS, OPPO, XIAOMI, VIVO, SAMSUNG, GOOGLE, OTHER }
    public record Snapshot(Family family,int api,String manufacturer,String model,boolean nfc,boolean touch,boolean arm64){}
    public record Capabilities(boolean overlayGranted,boolean notificationsEnabled,boolean batteryExempt,
        boolean pictureInPicture,boolean microphone,boolean camera,boolean fingerprintHardware){}
    private YDeviceCompat(){}
    /** Observed system capabilities only; no permission requests or OEM assumptions. */
    public static Capabilities capabilities(Context context){
        PackageManager pm=context.getPackageManager();
        android.app.NotificationManager notification=context.getSystemService(android.app.NotificationManager.class);
        android.os.PowerManager power=context.getSystemService(android.os.PowerManager.class);
        return new Capabilities(android.provider.Settings.canDrawOverlays(context),
            notification!=null&&notification.areNotificationsEnabled(),
            power!=null&&power.isIgnoringBatteryOptimizations(context.getPackageName()),
            pm.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE),
            pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
            pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT));
    }
    public static Family family(String manufacturer){
        String m=manufacturer==null?"":manufacturer.toLowerCase(Locale.ROOT);
        return switch(m){
            case "oneplus"->Family.ONEPLUS;case "oppo","realme"->Family.OPPO;case "xiaomi","redmi","poco"->Family.XIAOMI;
            case "vivo","iqoo"->Family.VIVO;case "samsung"->Family.SAMSUNG;case "google"->Family.GOOGLE;default->Family.OTHER;
        };
    }
    public static Snapshot inspect(Context context){
        PackageManager pm=context.getPackageManager();
        return new Snapshot(family(Build.MANUFACTURER),Build.VERSION.SDK_INT,Build.MANUFACTURER,Build.MODEL,
            pm.hasSystemFeature(PackageManager.FEATURE_NFC),pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
            java.util.Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"));
    }
    public static boolean granted(Context context,String permission){
        if(permission==null||permission.isEmpty())throw new IllegalArgumentException("permission");
        return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }
}
