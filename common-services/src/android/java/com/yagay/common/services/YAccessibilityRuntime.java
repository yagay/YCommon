package com.yagay.common.services;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

/** App-level accessibility facade over an app-owned AccessibilityService. Capability gating is optional
 * and defaults to allow; callers remain responsible for user consent and Play policy compliance. */
public final class YAccessibilityRuntime {
    public static final class Node {
        private final AccessibilityNodeInfo info;
        private final AccessibilityService service;

        private Node(AccessibilityNodeInfo info, AccessibilityService service) {
            this.info = info;
            this.service = service;
        }

        public String text() {
            CharSequence value = info.getText();
            return value == null ? "" : value.toString();
        }

        public String description() {
            CharSequence value = info.getContentDescription();
            return value == null ? "" : value.toString();
        }

        public String viewId() {
            return info.getViewIdResourceName() == null ? "" : info.getViewIdResourceName();
        }

        public String className() {
            CharSequence value = info.getClassName();
            return value == null ? "" : value.toString();
        }

        public String packageName() {
            CharSequence value = info.getPackageName();
            return value == null ? "" : value.toString();
        }

        public boolean clickable() { return info.isClickable(); }
        public boolean longClickable() { return info.isLongClickable(); }
        public boolean editable() { return info.isEditable(); }
        public boolean scrollable() { return info.isScrollable(); }
        public boolean checkable() { return info.isCheckable(); }
        public boolean checked() { return info.isChecked(); }
        public boolean enabled() { return info.isEnabled(); }
        public boolean visibleToUser() { return info.isVisibleToUser(); }
        public boolean focused() { return info.isFocused(); }
        public int childCount() { return info.getChildCount(); }

        public Rect bounds() {
            Rect rect = new Rect();
            info.getBoundsInScreen(rect);
            return rect;
        }

        public Node parent() {
            AccessibilityNodeInfo parent = info.getParent();
            return parent == null ? null : new Node(parent, service);
        }

        public List<Node> children() {
            List<Node> result = new ArrayList<>();
            for (int i = 0; i < info.getChildCount(); i++) {
                AccessibilityNodeInfo child = info.getChild(i);
                if (child != null) result.add(new Node(child, service));
            }
            return Collections.unmodifiableList(result);
        }

        public boolean click() { return action(AccessibilityNodeInfo.ACTION_CLICK, null); }
        public boolean longClick() { return action(AccessibilityNodeInfo.ACTION_LONG_CLICK, null); }
        public boolean scrollForward() { return action(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null); }
        public boolean scrollBackward() { return action(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null); }
        public boolean focus() { return action(AccessibilityNodeInfo.ACTION_FOCUS, null); }

        public boolean setText(String value) {
            Bundle arguments = new Bundle();
            arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    value == null ? "" : value);
            return action(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
        }

        private boolean action(int action, Bundle arguments) {
            try {
                return info.performAction(action, arguments);
            } catch (RuntimeException denied) {
                return false;
            }
        }
    }

    public record Snapshot(Node node, int depth, String path) {}

    private final AccessibilityService service;
    private final Predicate<String> gate;

    public YAccessibilityRuntime(AccessibilityService service) {
        this(service, capability -> true);
    }

    public YAccessibilityRuntime(AccessibilityService service, Predicate<String> gate) {
        this.service = service;
        this.gate = gate == null ? capability -> true : gate;
    }

    public boolean connected() {
        return gate.test("accessibility") && service != null;
    }

    private AccessibilityService requireService() {
        if (!gate.test("accessibility")) throw new SecurityException("Accessibility capability denied");
        if (service == null) throw new IllegalStateException("Accessibility service is not connected");
        return service;
    }

    public Node root() {
        AccessibilityService connected = requireService();
        try {
            AccessibilityNodeInfo root = connected.getRootInActiveWindow();
            return root == null ? null : new Node(root, connected);
        } catch (RuntimeException denied) {
            return null;
        }
    }

    public List<Node> windowRoots() {
        AccessibilityService connected = requireService();
        List<Node> result = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> windows = connected.getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    if (window == null) continue;
                    AccessibilityNodeInfo root = window.getRoot();
                    if (root != null) result.add(new Node(root, connected));
                }
            }
        } catch (RuntimeException denied) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(result);
    }

    public List<Snapshot> snapshot(int maxDepth, int maxNodes) {
        Node root = root();
        if (root == null) return Collections.emptyList();
        int depthLimit = Math.max(1, Math.min(maxDepth <= 0 ? 8 : maxDepth, 32));
        int nodeLimit = Math.max(1, Math.min(maxNodes <= 0 ? 300 : maxNodes, 5000));
        List<Snapshot> out = new ArrayList<>();
        walk(root, 0, "0", depthLimit, nodeLimit, out);
        return Collections.unmodifiableList(out);
    }

    private void walk(Node node, int depth, String path, int maxDepth, int maxNodes, List<Snapshot> out) {
        if (out.size() >= maxNodes) return;
        out.add(new Snapshot(node, depth, path));
        if (depth >= maxDepth) return;
        List<Node> children = node.children();
        for (int i = 0; i < children.size() && out.size() < maxNodes; i++) {
            walk(children.get(i), depth + 1, path + "." + i, maxDepth, maxNodes, out);
        }
    }

    public List<Node> find(String text, String viewId, boolean clickableOnly, int limit) {
        Node root = root();
        if (root == null) return Collections.emptyList();
        int max = Math.max(1, Math.min(limit <= 0 ? 50 : limit, 500));
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        String id = viewId == null ? "" : viewId;
        List<Node> out = new ArrayList<>();
        search(root, needle, id, clickableOnly, max, out, 0);
        return Collections.unmodifiableList(out);
    }

    private void search(Node node, String needle, String viewId, boolean clickableOnly,
            int max, List<Node> out, int depth) {
        if (out.size() >= max || depth > 32) return;
        boolean matchesText = needle.isEmpty()
                || node.text().toLowerCase(Locale.ROOT).contains(needle)
                || node.description().toLowerCase(Locale.ROOT).contains(needle);
        boolean matchesId = viewId.isEmpty() || node.viewId().equals(viewId);
        if (matchesText && matchesId && (!clickableOnly || node.clickable())) out.add(node);
        for (Node child : node.children()) {
            if (out.size() >= max) return;
            search(child, needle, viewId, clickableOnly, max, out, depth + 1);
        }
    }

    public boolean clickText(String text) {
        for (Node node : find(text, "", false, 10)) {
            Node current = node;
            for (int i = 0; i < 4 && current != null; i++) {
                if (current.clickable() && current.click()) return true;
                current = current.parent();
            }
        }
        return false;
    }

    public boolean tap(float x, float y) {
        AccessibilityService connected = requireService();
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build();
        try {
            return connected.dispatchGesture(gesture, null, null);
        } catch (RuntimeException denied) {
            return false;
        }
    }

    public boolean swipe(float x1, float y1, float x2, float y2, long durationMillis) {
        AccessibilityService connected = requireService();
        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        long duration = Math.max(20, Math.min(durationMillis <= 0 ? 300 : durationMillis, 10000));
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration)).build();
        try {
            return connected.dispatchGesture(gesture, null, null);
        } catch (RuntimeException denied) {
            return false;
        }
    }

    public byte[] screenshotPng() {
        AccessibilityService connected = requireService();
        if (Build.VERSION.SDK_INT < 30) return null;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Bitmap> result = new AtomicReference<>();
        try {
            connected.takeScreenshot(Display.DEFAULT_DISPLAY, commandExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override public void onSuccess(AccessibilityService.ScreenshotResult screenshot) {
                            try {
                                android.hardware.HardwareBuffer buffer = screenshot.getHardwareBuffer();
                                Bitmap wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.getColorSpace());
                                if (wrapped != null) result.set(wrapped.copy(Bitmap.Config.ARGB_8888, false));
                                buffer.close();
                            } catch (RuntimeException ignored) {
                            } finally {
                                latch.countDown();
                            }
                        }

                        @Override public void onFailure(int errorCode) {
                            latch.countDown();
                        }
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
        } catch (java.io.IOException error) {
            return null;
        }
    }

    private static Executor commandExecutor() {
        return runnable -> new Thread(runnable, "ycommon-accessibility").start();
    }
}
