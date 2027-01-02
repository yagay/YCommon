package com.yagay.common.files;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Validated, normalized hierarchical path/URI used by file-system adapters. Rejects traversal. */
public final class YFilePath {
    private final String scheme;
    private final String authority;
    private final String path;

    private YFilePath(String scheme, String authority, String path) {
        this.scheme = scheme;
        this.authority = authority;
        this.path = path;
    }

    public static YFilePath parse(String raw) {
        if (raw == null || raw.trim().isEmpty() || raw.length() > 8192) throw new IllegalArgumentException("path required");
        String value = raw.trim();
        String scheme;
        String authority = "";
        String path;
        int separator = value.indexOf("://");
        if (separator >= 0) {
            scheme = value.substring(0, separator).toLowerCase(Locale.ROOT);
            if (!scheme.matches("[a-z][a-z0-9+.-]{0,31}")) throw new IllegalArgumentException("invalid scheme");
            String rest = value.substring(separator + 3);
            int slash = rest.indexOf('/');
            if (slash < 0) {
                authority = rest;
                path = "";
            } else {
                authority = rest.substring(0, slash);
                path = rest.substring(slash);
            }
            if (authority.length() > 512 || authority.contains("\\") || authority.contains(".."))
                throw new IllegalArgumentException("invalid authority");
        } else if (value.startsWith("/")) {
            scheme = "file";
            path = value;
        } else {
            throw new IllegalArgumentException("absolute path or URI required");
        }
        if (value.indexOf('\0') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException("invalid path character");
        String normalized = normalize(path);
        return new YFilePath(scheme, authority, normalized);
    }

    public static String normalize(String raw) {
        if (raw == null) return "/";
        String value = raw.replace('\\', '/');
        if (value.length() > 4096) throw new IllegalArgumentException("path too long");
        List<String> segments = new ArrayList<>();
        for (String segment : value.split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) continue;
            if ("..".equals(segment) || segment.indexOf('\0') >= 0)
                throw new IllegalArgumentException("path traversal");
            String lower = segment.toLowerCase(Locale.ROOT);
            if (lower.contains("%2e") || lower.contains("%2f") || lower.contains("%5c"))
                throw new IllegalArgumentException("encoded path traversal");
            if (segment.length() > 255) throw new IllegalArgumentException("path segment too long");
            segments.add(segment);
        }
        if (segments.isEmpty()) return "/";
        StringBuilder out = new StringBuilder();
        for (String segment : segments) out.append('/').append(segment);
        return out.toString();
    }

    public String scheme() { return scheme; }
    public String authority() { return authority; }
    public String path() { return path; }
    public boolean isRoot() { return "/".equals(path); }

    public String name() {
        if (isRoot()) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    public String parentPath() {
        if (isRoot()) return "/";
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    public YFilePath parent() {
        return new YFilePath(scheme, authority, parentPath());
    }

    public YFilePath resolve(String child) {
        if (child == null || child.isEmpty()) return this;
        if (child.indexOf('\0') >= 0) throw new IllegalArgumentException("invalid child");
        String combined = isRoot() ? child : path + "/" + child;
        return new YFilePath(scheme, authority, normalize(combined));
    }

    public List<String> segments() {
        if (isRoot()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String segment : path.substring(1).split("/")) if (!segment.isEmpty()) out.add(segment);
        return Collections.unmodifiableList(out);
    }

    public String toUriString() {
        return scheme + "://" + authority + (path.isEmpty() ? "" : path);
    }

    @Override public String toString() { return toUriString(); }

    @Override public boolean equals(Object other) {
        if (!(other instanceof YFilePath)) return false;
        YFilePath that = (YFilePath) other;
        return scheme.equals(that.scheme) && authority.equals(that.authority) && path.equals(that.path);
    }

    @Override public int hashCode() {
        int result = scheme.hashCode();
        result = 31 * result + authority.hashCode();
        return 31 * result + path.hashCode();
    }
}
