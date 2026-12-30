package com.yagay.common.services.hosted;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import com.yagay.common.sdk.YCommonAndroid;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Accessibility bridge. Node/action access is only exposed through a granted hosted capability. */
public final class YHostedAccessibilityService extends AccessibilityService {
    public static final String META_NODE_ACCESS = "com.yagay.common.hosted.ACCESSIBILITY_NODE_ACCESS";
    public static final String META_EVENTS = "com.yagay.common.hosted.ACCESSIBILITY_EVENTS";

    private static volatile YHostedAccessibilityService current;
    private boolean nodeAccessEnabled;
    private boolean eventPublishingEnabled;

    static YHostedAccessibilityService current() { return current; }

    boolean nodeAccessEnabled() { return nodeAccessEnabled; }

    boolean eventsEnabled() { return eventPublishingEnabled; }

    private boolean metaBoolean(String key) {
        try {
            android.content.pm.ApplicationInfo app = getApplicationInfo();
            android.os.Bundle meta = app == null ? null : app.metaData;
            return meta != null && meta.getBoolean(key, false);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        current = this;
        nodeAccessEnabled = metaBoolean(META_NODE_ACCESS);
        eventPublishingEnabled = metaBoolean(META_EVENTS);
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                if (nodeAccessEnabled) {
                    info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                            | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                            | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
                }
                info.eventTypes = eventPublishingEnabled
                        ? (AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                            | AccessibilityEvent.TYPE_WINDOWS_CHANGED
                            | AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                            | AccessibilityEvent.TYPE_VIEW_CLICKED
                            | AccessibilityEvent.TYPE_VIEW_SCROLLED)
                        : 0;
                setServiceInfo(info);
            }
        } catch (RuntimeException ignored) {}
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!eventPublishingEnabled || event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (!pkg.matches("[A-Za-z0-9_.-]{1,80}")) return;
        try {
            YCommonAndroid.get().services().require(YHostedServices.class).events()
                    .publish(pkg, "accessibility", "type_" + event.getEventType());
        } catch (RuntimeException | LinkageError ignored) {}
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (current == this) current = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (current == this) current = null;
        super.onDestroy();
    }

    AccessibilityNodeInfo rootNode() {
        if (!nodeAccessEnabled) return null;
        try { return getRootInActiveWindow(); }
        catch (RuntimeException denied) { return null; }
    }

    List<AccessibilityWindowInfo> windows() {
        if (!nodeAccessEnabled) return Collections.emptyList();
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            return windows == null ? Collections.emptyList() : windows;
        } catch (RuntimeException denied) { return Collections.emptyList(); }
    }

    boolean performAction(AccessibilityNodeInfo node, int action, Bundle arguments) {
        if (!nodeAccessEnabled) return false;
        try { return node != null && node.performAction(action, arguments); }
        catch (RuntimeException denied) { return false; }
    }

    boolean dispatchGesture(GestureDescription gesture, AccessibilityService.GestureResultCallback callback) {
        if (!nodeAccessEnabled) return false;
        try { return dispatchGesture(gesture, callback, null); }
        catch (RuntimeException denied) { return false; }
    }

    byte[] screenshotPng() {
        if (!nodeAccessEnabled || Build.VERSION.SDK_INT < 30) return null;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Bitmap> result = new AtomicReference<>();
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, commandExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult screenshot) {
                    try {
                        android.hardware.HardwareBuffer buffer = screenshot.getHardwareBuffer();
                        Bitmap wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.getColorSpace());
                        if (wrapped != null) result.set(wrapped.copy(Bitmap.Config.ARGB_8888, false));
                        buffer.close();
                    } catch (RuntimeException ignored) {
                    } finally { latch.countDown(); }
                }
                @Override public void onFailure(int errorCode) { latch.countDown(); }
            });
            latch.await(5, TimeUnit.SECONDS);
        } catch (RuntimeException | InterruptedException error) {
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
            return null;
        }
        Bitmap bitmap = result.get();
        if (bitmap == null) return null;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            bitmap.recycle();
            return out.toByteArray();
        } catch (java.io.IOException error) { return null; }
    }

    private static Executor commandExecutor() {
        return runnable -> new Thread(runnable, "ycommon-accessibility").start();
    }
}
