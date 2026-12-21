package com.yagay.common.sdk.locale;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;
import java.util.Locale;
import java.util.Objects;

/** App-local persistent choice. Wrap Activity context before inflating views; never mutate process defaults. */
public final class YLocaleManager {
    private static final String PREFS = "ycommon_locale_v1";
    private final SharedPreferences preferences;
    public YLocaleManager(Context context) {
        Context app = context.getApplicationContext();
        preferences = (app == null ? context : app).getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    public String localChoice() { return safe(preferences.getString("local",YLocalePolicy.INHERIT),true,YLocalePolicy.INHERIT); }
    public String effectiveChoice() {
        return YLocalePolicy.resolve(localChoice(),safe(preferences.getString("host",null),false,null));
    }
    public void setLocalChoice(String choice) {
        preferences.edit().putString("local",YLocalePolicy.validate(choice,true)).apply();
    }
    /** Called by the authenticated bridge on a worker, not by untrusted broadcasts or Hook hot paths. */
    public void updateHostChoice(String choice) {
        if (choice != null) YLocalePolicy.validate(choice,false);
        if (Objects.equals(choice,preferences.getString("host",null))) return;
        SharedPreferences.Editor editor = preferences.edit();
        if (choice == null) editor.remove("host"); else editor.putString("host",choice);
        editor.apply();
    }
    public Locale effectiveLocale() {
        return YLocalePolicy.locale(effectiveChoice(),Resources.getSystem().getConfiguration().getLocales().get(0));
    }
    public Context wrap(Context base) { return localizedContext(base,effectiveChoice()); }
    /** A module context must own the resources, never the injected target's context. */
    public static Context localizedContext(Context base, String choice) {
        YLocalePolicy.validate(choice,false);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        LocaleList system = Resources.getSystem().getConfiguration().getLocales();
        Locale locale = YLocalePolicy.locale(choice,system.get(0));
        config.setLocales(YLocalePolicy.SYSTEM.equals(choice) ? system : new LocaleList(locale));
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }
    /** Retain returned subscription and close on destruction; callbacks run on the main thread. */
    public AutoCloseable observe(Runnable observer) {
        Objects.requireNonNull(observer);
        SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs,key) -> {
            if ("local".equals(key) || "host".equals(key)) observer.run();
        };
        preferences.registerOnSharedPreferenceChangeListener(listener);
        return () -> preferences.unregisterOnSharedPreferenceChangeListener(listener);
    }
    private static String safe(String value, boolean inherit, String fallback) {
        try { return YLocalePolicy.validate(value,inherit); } catch (IllegalArgumentException e) { return fallback; }
    }
}
