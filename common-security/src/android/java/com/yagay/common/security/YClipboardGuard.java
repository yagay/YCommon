package com.yagay.common.security;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;

/** Clipboard helpers for secrets and short-lived sensitive text. On Android 13+ clips are marked
 * sensitive so the system can suppress previews; on older platforms the caller should keep the
 * clear timeout short and treat the clipboard as observable. Never logs clip contents. */
public final class YClipboardGuard {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable pendingClear;

    private YClipboardGuard() {}

    public static void copyText(Context context, CharSequence text, String label) {
        copy(context, text, label, false);
    }

    public static void copySensitive(Context context, CharSequence text, String label) {
        copy(context, text, label, true);
    }

    private static void copy(Context context, CharSequence text, String label, boolean sensitive) {
        if (context == null) throw new IllegalArgumentException("context");
        if (text == null) throw new IllegalArgumentException("text");
        if (text.length() > 64 * 1024) throw new IllegalArgumentException("clipboard text limit");
        ClipboardManager manager = context.getApplicationContext().getSystemService(ClipboardManager.class);
        if (manager == null) throw new IllegalStateException("clipboard unavailable");
        ClipData clip = ClipData.newPlainText(label == null ? "text" : label, text);
        if (sensitive && Build.VERSION.SDK_INT >= 33) {
            PersistableBundle extras = clip.getDescription().getExtras();
            if (extras == null) extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
        manager.setPrimaryClip(clip);
    }

    public static boolean isSensitive(Context context) {
        if (context == null) return false;
        ClipboardManager manager = context.getApplicationContext().getSystemService(ClipboardManager.class);
        if (manager == null || !manager.hasPrimaryClip()) return false;
        ClipData clip = manager.getPrimaryClip();
        if (clip == null) return false;
        ClipDescription description = clip.getDescription();
        if (description == null || Build.VERSION.SDK_INT < 33) return false;
        PersistableBundle extras = description.getExtras();
        return extras != null && extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false);
    }

    public static boolean clear(Context context) {
        if (context == null) return false;
        ClipboardManager manager = context.getApplicationContext().getSystemService(ClipboardManager.class);
        if (manager == null) return false;
        try {
            manager.clearPrimaryClip();
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static void clearIfSensitive(Context context) {
        if (Build.VERSION.SDK_INT < 33 || isSensitive(context)) clear(context);
    }

    /** Schedule a clipboard clear on the main looper; a new schedule replaces the previous one. */
    public static void scheduleClear(Context context, long delayMillis) {
        if (context == null) throw new IllegalArgumentException("context");
        if (delayMillis < 1 || delayMillis > 10 * 60 * 1000L) throw new IllegalArgumentException("delay");
        final Context app = context.getApplicationContext();
        cancelScheduledClear();
        pendingClear = () -> {
            pendingClear = null;
            clearIfSensitive(app);
        };
        MAIN.postDelayed(pendingClear, delayMillis);
    }

    public static void cancelScheduledClear() {
        if (pendingClear != null) {
            MAIN.removeCallbacks(pendingClear);
            pendingClear = null;
        }
    }
}
