package com.yagay.common.services.hosted;

import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/** Capability-gated node/action/gesture facade over [YHostedAccessibilityService]. */
public final class YHostedAccessibilityBridge {
    public static final class Node {
        private final AccessibilityNodeInfo info;
        private final YHostedAccessibilityService service;

        private Node(AccessibilityNodeInfo info, YHostedAccessibilityService service) {
            this.info = info;
            this.service = service;
        }

        public String text() { CharSequence value = info.getText(); return value == null ? "" : value.toString(); }
        public String description() { CharSequence value = info.getContentDescription(); return value == null ? "" : value.toString(); }
        public String viewId() { return info.getViewIdResourceName() == null ? "" : info.getViewIdResourceName(); }
        public String className() { CharSequence value = info.getClassName(); return value == null ? "" : value.toString(); }
        public String packageName() { CharSequence value = info.getPackageName(); return value == null ? "" : value.toString(); }
        public boolean clickable() { return info.isClickable(); }
        public boolean longClickable() { return info.isLongClickable(); }
        public boolean editable() { return info.isEditable(); }
        public boolean scrollable() { return info.isScrollable(); }
        public boolean checkable() { return info.isCheckable(); }
        public boolean checked() { return info.isChecked(); }
        public boolean enabled() { return info.isEnabled(); }
        public boolean visibleToUser() { return info.isVisibleToUser(); }
        public boolean focused() { return info.isFocused(); }
        public Rect bounds() { Rect rect = new Rect(); info.getBoundsInScreen(rect); return rect; }
        public int childCount() { return info.getChildCount(); }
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
        public boolean click() { return service.performAction(info, AccessibilityNodeInfo.ACTION_CLICK, null); }
        public boolean longClick() { return service.performAction(info, AccessibilityNodeInfo.ACTION_LONG_CLICK, null); }
        public boolean setText(String value) {
            Bundle arguments = new Bundle();
            arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value == null ? "" : value);
            return service.performAction(info, AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
        }
        public boolean scrollForward() { return service.performAction(info, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null); }
        public boolean scrollBackward() { return service.performAction(info, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null); }
        public boolean focus() { return service.performAction(info, AccessibilityNodeInfo.ACTION_FOCUS, null); }
    }

    public record Snapshot(Node node, int depth, String path) {}

    private final Predicate<String> gate;

    YHostedAccessibilityBridge(Predicate<String> gate) {
        this.gate = gate == null ? capability -> true : gate;
    }

    private YHostedAccessibilityService requireService() {
        if (!gate.test("accessibility")) throw new SecurityException("Hosted capability denied: accessibility");
        YHostedAccessibilityService service = YHostedAccessibilityService.current();
        if (service == null) throw new IllegalStateException("Accessibility service is not connected");
        if (!service.nodeAccessEnabled()) throw new SecurityException("Host accessibility node access is not enabled");
        return service;
    }

    public boolean connected() {
        YHostedAccessibilityService service = YHostedAccessibilityService.current();
        return gate.test("accessibility") && service != null && service.nodeAccessEnabled();
    }

    public Node root() {
        YHostedAccessibilityService service = requireService();
        AccessibilityNodeInfo root = service.rootNode();
        return root == null ? null : new Node(root, service);
    }

    public List<Node> windowRoots() {
        YHostedAccessibilityService service = requireService();
        List<Node> result = new ArrayList<>();
        for (AccessibilityWindowInfo window : service.windows()) {
            AccessibilityNodeInfo root = window.getRoot();
            if (root != null) result.add(new Node(root, service));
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
        String needle = text == null ? "" : text.trim().toLowerCase(java.util.Locale.ROOT);
        List<Node> out = new ArrayList<>();
        search(root, needle, viewId == null ? "" : viewId, clickableOnly, max, out, 0);
        return Collections.unmodifiableList(out);
    }

    private void search(Node node, String needle, String viewId, boolean clickableOnly, int max, List<Node> out, int depth) {
        if (out.size() >= max || depth > 32) return;
        boolean matchesText = needle.isEmpty() || node.text().toLowerCase(java.util.Locale.ROOT).contains(needle)
                || node.description().toLowerCase(java.util.Locale.ROOT).contains(needle);
        boolean matchesId = viewId.isEmpty() || node.viewId().equals(viewId);
        if (matchesText && matchesId && (!clickableOnly || node.clickable())) out.add(node);
        for (Node child : node.children()) {
            if (out.size() >= max) return;
            search(child, needle, viewId, clickableOnly, max, out, depth + 1);
        }
    }

    public boolean clickText(String text) {
        List<Node> nodes = find(text, "", false, 10);
        for (Node node : nodes) {
            Node current = node;
            for (int i = 0; i < 4 && current != null; i++) {
                if (current.clickable() && current.click()) return true;
                current = current.parent();
            }
        }
        return false;
    }

    public boolean tap(float x, float y) {
        YHostedAccessibilityService service = requireService();
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build();
        return service.dispatchGesture(gesture, null);
    }

    public boolean swipe(float x1, float y1, float x2, float y2, long durationMillis) {
        YHostedAccessibilityService service = requireService();
        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        long duration = Math.max(20, Math.min(durationMillis <= 0 ? 300 : durationMillis, 10000));
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration)).build();
        return service.dispatchGesture(gesture, null);
    }

    public byte[] screenshotPng() {
        if (Build.VERSION.SDK_INT < 30) return null;
        return requireService().screenshotPng();
    }
}
