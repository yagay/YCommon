package com.yagay.common.security;

import android.app.Activity;
import android.app.Dialog;
import android.view.Window;
import android.view.WindowManager;

/** FLAG_SECURE helpers for sensitive screens, dialogs and media overlays. Prevents screenshots,
 * screen recording and non-secure displays from showing protected content. */
public final class YSecureWindow {
    private YSecureWindow() {}

    public static void apply(Window window, boolean secure) {
        if (window == null) throw new IllegalArgumentException("window");
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    public static void apply(Activity activity, boolean secure) {
        if (activity == null) throw new IllegalArgumentException("activity");
        apply(activity.getWindow(), secure);
    }

    public static void apply(Dialog dialog, boolean secure) {
        if (dialog == null) throw new IllegalArgumentException("dialog");
        apply(dialog.getWindow(), secure);
    }

    public static boolean isSecure(Window window) {
        return window != null && (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }
}
