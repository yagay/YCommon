package com.yagay.common.sdk.locale;

import java.util.*;

/** Stable language policy shared by applications and injected processes. No global Locale mutation. */
public final class YLocalePolicy {
    public static final String INHERIT = "inherit", SYSTEM = "system";
    public static final List<String> LANGUAGES = Collections.unmodifiableList(Arrays.asList(
        "zh-Hans","zh-Hant","en","ja","ko","de","fr","es","pt","ru"));
    private YLocalePolicy() {}
    public static String validate(String value, boolean allowInherit) {
        if (SYSTEM.equals(value) || LANGUAGES.contains(value) || (allowInherit && INHERIT.equals(value))) return value;
        throw new IllegalArgumentException("Unsupported language preference");
    }
    /** Explicit local choice wins; unavailable/disabled host falls back to system. */
    public static String resolve(String local, String host) {
        validate(local,true);
        if (!INHERIT.equals(local)) return local;
        return host == null ? SYSTEM : validate(host,false);
    }
    public static String supportedTag(Locale locale) {
        Objects.requireNonNull(locale);
        String lang = locale.getLanguage();
        if ("zh".equals(lang)) {
            String script = locale.getScript(), country = locale.getCountry();
            return "Hant".equals(script) || (script.isEmpty() && Arrays.asList("TW","HK","MO").contains(country)) ? "zh-Hant" : "zh-Hans";
        }
        return LANGUAGES.contains(lang) ? lang : "en";
    }
    public static Locale locale(String effective, Locale system) {
        validate(effective,false);
        return SYSTEM.equals(effective) ? Objects.requireNonNull(system) : Locale.forLanguageTag(effective);
    }
    public static String displayName(String choice, Locale displayLocale) {
        validate(choice,false);
        if (SYSTEM.equals(choice)) throw new IllegalArgumentException("Translate system label in application resources");
        Locale locale = Locale.forLanguageTag(choice);
        return locale.getDisplayName(displayLocale);
    }
}
