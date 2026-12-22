package com.yagay.common.services;

import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.util.*;

/** Bounded HTTPS transport; exact host allowlist, platform TLS verification, no automatic redirect/retry.
 * Compose with RequestCoordinator for caller-scoped concurrency and retry policies. Never logs payloads. */
public final class YHttpClient {
    private final Set<String> hosts;
    private final int connectMillis, readMillis, maxBytes;

    public YHttpClient(Collection<String> hosts, int connectMillis, int readMillis, int maxBytes) {
        if (hosts == null || hosts.isEmpty() || hosts.size() > 64 || connectMillis < 1 || connectMillis > 120000
            || readMillis < 1 || readMillis > 120000 || maxBytes < 1 || maxBytes > 8*1024*1024)
            throw new IllegalArgumentException("transport limits");
        Set<String> normalized = new HashSet<>();
        for (String h : hosts) {
            if (h == null || !h.matches("[A-Za-z0-9.-]{1,253}") || h.startsWith(".") || h.endsWith("."))
                throw new IllegalArgumentException("invalid host");
            normalized.add(h.toLowerCase(Locale.ROOT));
        }
        this.hosts = Collections.unmodifiableSet(normalized);
        this.connectMillis = connectMillis; this.readMillis = readMillis; this.maxBytes = maxBytes;
    }
    public record Response(int status, Map<String,List<String>> headers, byte[] body) {
        public Response {
            Map<String,List<String>> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            headers.forEach((k,v) -> { if (k != null && v != null) copy.put(k, Collections.unmodifiableList(new ArrayList<>(v))); });
            headers = Collections.unmodifiableMap(copy);
            body = body.clone();
        }
        @Override public byte[] body() { return body.clone(); }
        public boolean successful() { return status >= 200 && status < 300; }
    }
    public URI validateEndpoint(String address) {
        URI uri = URI.create(address);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null ||
            !hosts.contains(uri.getHost().toLowerCase(Locale.ROOT)) || uri.getUserInfo() != null ||
            uri.getFragment() != null || (uri.getPort() != -1 && uri.getPort() != 443))
            throw new IllegalArgumentException("endpoint not allowed");
        return uri;
    }
    public Response execute(String address, String method, Map<String,String> headers, byte[] body) throws IOException {
        URI uri = validateEndpoint(address);
        if (!Arrays.asList("GET","HEAD","POST","PUT","DELETE").contains(method)) throw new IllegalArgumentException("method");
        byte[] payload = body == null ? new byte[0] : body.clone();
        if (payload.length > maxBytes || (payload.length > 0 && !("POST".equals(method) || "PUT".equals(method))))
            throw new IllegalArgumentException("request body");
        if (headers.size() > 64) throw new IllegalArgumentException("header limit");
        Map<String,String> safe = new LinkedHashMap<>();
        for (var h : headers.entrySet()) {
            String key = h.getKey(), value = h.getValue();
            if (key == null || !key.matches("[A-Za-z0-9!#$%&'*+.^_|~-]{1,128}") || value == null ||
                value.length() > 8192 || value.chars().anyMatch(c -> c < 32 || c == 127) ||
                Arrays.asList("host","connection","content-length","transfer-encoding","accept-encoding").contains(key.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("invalid header");
            safe.put(key, value);
        }
        HttpsURLConnection conn = (HttpsURLConnection) uri.toURL().openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectMillis); conn.setReadTimeout(readMillis);
            conn.setUseCaches(false); conn.setRequestMethod(method);
            conn.setRequestProperty("Accept-Encoding", "identity");
            safe.forEach(conn::setRequestProperty);
            if ("POST".equals(method) || "PUT".equals(method)) {
                conn.setDoOutput(true); conn.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = conn.getOutputStream()) { out.write(payload); }
            }
            int status = conn.getResponseCode();
            Map<String,List<String>> responseHeaders = conn.getHeaderFields();
            InputStream input = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (input != null) try (InputStream in = input) {
                byte[] buffer = new byte[8192]; int n;
                while ((n = in.read(buffer)) != -1) {
                    if (n > maxBytes - bytes.size()) throw new IOException("response size limit");
                    bytes.write(buffer, 0, n);
                }
            }
            return new Response(status, responseHeaders, bytes.toByteArray());
        } finally { conn.disconnect(); }
    }
}
