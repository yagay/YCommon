package com.yagay.common.services.hosted;

import android.util.Xml;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.xmlpull.v1.XmlPullParser;

/** Small generic WebDAV client with Basic/Bearer auth and PROPFIND listing. */
public final class YHostedWebDav {
    public record Entry(String href, String name, boolean directory, long bytes, String lastModified, String etag) {}
    public record Credentials(String username, String password, String bearerToken) {
        public static Credentials basic(String username, String password) { return new Credentials(username, password, null); }
        public static Credentials bearer(String token) { return new Credentials(null, null, token); }
    }

    private final OkHttpClient client;
    private final Credentials credentials;

    public YHostedWebDav(OkHttpClient client, Credentials credentials) {
        this.client = client;
        this.credentials = credentials;
    }

    private Request.Builder auth(Request.Builder builder) {
        if (credentials == null) return builder;
        if (credentials.bearerToken() != null && !credentials.bearerToken().isEmpty())
            return builder.header("Authorization", "Bearer " + credentials.bearerToken());
        if (credentials.username() != null)
            return builder.header("Authorization", okhttp3.Credentials.basic(credentials.username(),
                    credentials.password() == null ? "" : credentials.password()));
        return builder;
    }

    public List<Entry> list(String url) throws IOException {
        Request request = auth(new Request.Builder().url(url)).method("PROPFIND",
                RequestBody.create("<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getetag/></d:prop></d:propfind>",
                        MediaType.parse("application/xml; charset=utf-8")))
                .header("Depth", "1").build();
        try (Response response = client.newCall(request).execute()) {
            if (response.code() != 207 && !response.isSuccessful())
                throw new IOException("WebDAV HTTP " + response.code());
            String body = response.body() == null ? "" : response.body().string();
            return Collections.unmodifiableList(parseMultiStatus(body));
        }
    }

    public byte[] get(String url, int maxBytes) throws IOException {
        Request request = auth(new Request.Builder().url(url)).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("WebDAV HTTP " + response.code());
            if (response.body() == null) return new byte[0];
            try (InputStream in = response.body().byteStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[65536];
                int n, total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > maxBytes) throw new IOException("WebDAV response exceeds limit");
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        }
    }

    public void put(String url, byte[] data, String contentType) throws IOException {
        Request request = auth(new Request.Builder().url(url)).put(RequestBody.create(data,
                MediaType.parse(contentType == null ? "application/octet-stream" : contentType))).build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("WebDAV HTTP " + response.code());
        }
    }

    public void mkdir(String url) throws IOException {
        Request request = auth(new Request.Builder().url(url)).method("MKCOL", null).build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() && response.code() != 405) throw new IOException("WebDAV HTTP " + response.code());
        }
    }

    public void delete(String url) throws IOException {
        Request request = auth(new Request.Builder().url(url)).delete().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() && response.code() != 404) throw new IOException("WebDAV HTTP " + response.code());
        }
    }

    public void move(String sourceUrl, String destinationUrl) throws IOException {
        Request request = auth(new Request.Builder().url(sourceUrl)).method("MOVE", null)
                .header("Destination", destinationUrl).header("Overwrite", "T").build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("WebDAV HTTP " + response.code());
        }
    }

    public void copy(String sourceUrl, String destinationUrl) throws IOException {
        Request request = auth(new Request.Builder().url(sourceUrl)).method("COPY", null)
                .header("Destination", destinationUrl).header("Overwrite", "T").build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("WebDAV HTTP " + response.code());
        }
    }

    public static List<Entry> parseMultiStatus(String xml) {
        List<Entry> entries = new ArrayList<>();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new java.io.StringReader(xml));
            String href = null, modified = "", etag = "";
            long bytes = -1;
            boolean directory = false;
            boolean inResponse = false;
            String currentTag = "";
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    currentTag = parser.getName() == null ? "" : parser.getName();
                    if ("response".equalsIgnoreCase(currentTag)) {
                        inResponse = true; href = null; modified = ""; etag = ""; bytes = -1; directory = false;
                    } else if (inResponse && "collection".equalsIgnoreCase(currentTag)) {
                        directory = true;
                    }
                } else if (event == XmlPullParser.TEXT && inResponse) {
                    String text = parser.getText();
                    if (text != null) {
                        if ("href".equalsIgnoreCase(currentTag)) href = href == null ? text.trim() : href;
                        else if ("getcontentlength".equalsIgnoreCase(currentTag)) {
                            try { bytes = Long.parseLong(text.trim()); } catch (NumberFormatException ignored) {}
                        } else if ("getlastmodified".equalsIgnoreCase(currentTag)) modified = text.trim();
                        else if ("getetag".equalsIgnoreCase(currentTag)) etag = text.trim();
                    }
                } else if (event == XmlPullParser.END_TAG && "response".equalsIgnoreCase(parser.getName())) {
                    if (inResponse && href != null && !href.isEmpty()) {
                        String normalized = href.endsWith("/") && href.length() > 1 ? href.substring(0, href.length() - 1) : href;
                        int slash = normalized.lastIndexOf('/');
                        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
                        entries.add(new Entry(href, name, directory || href.endsWith("/"), bytes, modified, etag));
                    }
                    inResponse = false;
                }
                event = parser.next();
            }
        } catch (Exception malformed) {
            return entries;
        }
        return entries;
    }
}
