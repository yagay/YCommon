package com.yagay.common.files;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded OPML, GPX and KML helpers built on the secure YXmlCodec parser/tree. */
public final class YXmlFormats {
    public record Outline(String text, String title, String type, String xmlUrl, String htmlUrl, List<Outline> children) {
        public Outline {
            text = clean(text, 500);
            title = clean(title, 500);
            type = clean(type, 64);
            xmlUrl = clean(xmlUrl, 2048);
            htmlUrl = clean(htmlUrl, 2048);
            List<Outline> copy = new ArrayList<>();
            if (children != null) {
                if (children.size() > 5000) throw new IllegalArgumentException("outline limit");
                copy.addAll(children);
            }
            children = Collections.unmodifiableList(copy);
        }

        public Outline(String text, String xmlUrl) {
            this(text, text, "rss", xmlUrl, "", Collections.emptyList());
        }
    }

    public record Waypoint(double latitude, double longitude, String name, String description) {
        public Waypoint {
            if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) throw new IllegalArgumentException("latitude");
            if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) throw new IllegalArgumentException("longitude");
            name = clean(name, 500);
            description = clean(description, 2000);
        }
    }

    public record Placemark(String name, String description, double latitude, double longitude) {
        public Placemark {
            name = clean(name, 500);
            description = clean(description, 2000);
            if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) throw new IllegalArgumentException("latitude");
            if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) throw new IllegalArgumentException("longitude");
        }
    }

    private YXmlFormats() {}

    private static String clean(String value, int max) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static Map<String, String> attrs(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i + 1] != null && !pairs[i + 1].isEmpty()) map.put(pairs[i], pairs[i + 1]);
        return map;
    }

    public static List<Outline> parseOpml(String xml) throws IOException {
        YXmlCodec.Node root = YXmlCodec.parse(xml);
        if (!"opml".equalsIgnoreCase(root.name())) throw new IOException("OPML root required");
        YXmlCodec.Node body = root.child("body");
        if (body == null) throw new IOException("OPML body required");
        List<Outline> out = new ArrayList<>();
        for (YXmlCodec.Node node : body.children("outline")) {
            out.add(outline(node, 0));
            if (out.size() >= 5000) throw new IOException("OPML outline limit");
        }
        return Collections.unmodifiableList(out);
    }

    private static Outline outline(YXmlCodec.Node node, int depth) throws IOException {
        if (depth > 32) throw new IOException("OPML depth limit");
        List<Outline> children = new ArrayList<>();
        for (YXmlCodec.Node child : node.children("outline")) {
            children.add(outline(child, depth + 1));
            if (children.size() > 5000) throw new IOException("OPML outline limit");
        }
        return new Outline(node.attribute("text"), node.attribute("title"), node.attribute("type"),
            node.attribute("xmlUrl"), node.attribute("htmlUrl"), children);
    }

    public static String writeOpml(String title, List<Outline> outlines) {
        Map<String, String> rootAttrs = attrs("version", "2.0");
        YXmlCodec.Node root = new YXmlCodec.Node("opml", rootAttrs);
        YXmlCodec.Node head = new YXmlCodec.Node("head", Collections.emptyMap());
        head.addChild(new YXmlCodec.Node("title", Collections.emptyMap()).appendText(clean(title, 500)));
        root.addChild(head);
        YXmlCodec.Node body = new YXmlCodec.Node("body", Collections.emptyMap());
        if (outlines != null) for (Outline outline : outlines) body.addChild(outlineNode(outline, 0));
        root.addChild(body);
        return YXmlCodec.document(root);
    }

    private static YXmlCodec.Node outlineNode(Outline outline, int depth) {
        if (depth > 32) throw new IllegalArgumentException("OPML depth limit");
        Map<String, String> attributes = attrs("text", outline.text(), "title", outline.title(),
            "type", outline.type(), "xmlUrl", outline.xmlUrl(), "htmlUrl", outline.htmlUrl());
        YXmlCodec.Node node = new YXmlCodec.Node("outline", attributes);
        for (Outline child : outline.children()) node.addChild(outlineNode(child, depth + 1));
        return node;
    }

    public static List<Waypoint> parseGpx(String xml) throws IOException {
        YXmlCodec.Node root = YXmlCodec.parse(xml);
        if (!"gpx".equalsIgnoreCase(root.name())) throw new IOException("GPX root required");
        List<YXmlCodec.Node> nodes = new ArrayList<>();
        collect(root, "wpt", nodes, 0);
        if (nodes.size() > 5000) throw new IOException("GPX waypoint limit");
        List<Waypoint> out = new ArrayList<>();
        for (YXmlCodec.Node node : nodes) {
            double lat = coordinate(node.attribute("lat"), "latitude");
            double lon = coordinate(node.attribute("lon"), "longitude");
            try { out.add(new Waypoint(lat, lon, textOf(node, "name"), textOf(node, "desc"))); }
            catch (IllegalArgumentException invalid) { throw new IOException("invalid GPX waypoint", invalid); }
        }
        return Collections.unmodifiableList(out);
    }

    private static double coordinate(String raw, String label) throws IOException {
        if (raw == null) throw new IOException(label + " required");
        try { return Double.parseDouble(raw.trim()); }
        catch (NumberFormatException invalid) { throw new IOException("invalid " + label, invalid); }
    }

    private static String textOf(YXmlCodec.Node node, String child) {
        YXmlCodec.Node found = node.child(child);
        return found == null ? "" : found.trimmedText();
    }

    private static void collect(YXmlCodec.Node node, String name, List<YXmlCodec.Node> out, int depth) throws IOException {
        if (depth > 32) throw new IOException("XML depth limit");
        for (YXmlCodec.Node child : node.children()) {
            if (name.equalsIgnoreCase(child.name())) out.add(child);
            collect(child, name, out, depth + 1);
        }
    }

    public static String writeGpx(String name, List<Waypoint> waypoints) {
        Map<String, String> attrs = attrs("version", "1.1", "creator", "YCommon", "xmlns", "http://www.topografix.com/GPX/1/1");
        YXmlCodec.Node root = new YXmlCodec.Node("gpx", attrs);
        YXmlCodec.Node metadata = new YXmlCodec.Node("metadata", Collections.emptyMap());
        metadata.addChild(new YXmlCodec.Node("name", Collections.emptyMap()).appendText(clean(name, 500)));
        root.addChild(metadata);
        if (waypoints != null) {
            if (waypoints.size() > 5000) throw new IllegalArgumentException("GPX waypoint limit");
            for (Waypoint waypoint : waypoints) {
                YXmlCodec.Node wpt = new YXmlCodec.Node("wpt", attrs("lat", Double.toString(waypoint.latitude()),
                    "lon", Double.toString(waypoint.longitude())));
                if (!waypoint.name().isEmpty()) wpt.addChild(new YXmlCodec.Node("name", Collections.emptyMap()).appendText(waypoint.name()));
                if (!waypoint.description().isEmpty()) wpt.addChild(new YXmlCodec.Node("desc", Collections.emptyMap()).appendText(waypoint.description()));
                root.addChild(wpt);
            }
        }
        return YXmlCodec.document(root);
    }

    public static List<Placemark> parseKml(String xml) throws IOException {
        YXmlCodec.Node root = YXmlCodec.parse(xml);
        if (!"kml".equalsIgnoreCase(root.name())) throw new IOException("KML root required");
        List<YXmlCodec.Node> nodes = new ArrayList<>();
        collect(root, "Placemark", nodes, 0);
        if (nodes.size() > 5000) throw new IOException("KML placemark limit");
        List<Placemark> out = new ArrayList<>();
        for (YXmlCodec.Node placemark : nodes) {
            YXmlCodec.Node point = findFirst(placemark, "Point", 0);
            if (point == null) continue;
            YXmlCodec.Node coordinates = findFirst(point, "coordinates", 0);
            if (coordinates == null) continue;
            String raw = coordinates.trimmedText();
            String[] parts = raw.split("\\s+")[0].split(",");
            if (parts.length < 2) throw new IOException("KML coordinates");
            double lon = coordinate(parts[0], "longitude");
            double lat = coordinate(parts[1], "latitude");
            try { out.add(new Placemark(textOf(placemark, "name"), textOf(placemark, "description"), lat, lon)); }
            catch (IllegalArgumentException invalid) { throw new IOException("invalid KML placemark", invalid); }
        }
        return Collections.unmodifiableList(out);
    }

    private static YXmlCodec.Node findFirst(YXmlCodec.Node node, String name, int depth) throws IOException {
        if (depth > 32) throw new IOException("XML depth limit");
        for (YXmlCodec.Node child : node.children()) {
            if (name.equalsIgnoreCase(child.name())) return child;
            YXmlCodec.Node nested = findFirst(child, name, depth + 1);
            if (nested != null) return nested;
        }
        return null;
    }

    public static String writeKml(String name, List<Placemark> placemarks) {
        YXmlCodec.Node root = new YXmlCodec.Node("kml", attrs("xmlns", "http://www.opengis.net/kml/2.2"));
        YXmlCodec.Node document = new YXmlCodec.Node("Document", Collections.emptyMap());
        document.addChild(new YXmlCodec.Node("name", Collections.emptyMap()).appendText(clean(name, 500)));
        if (placemarks != null) {
            if (placemarks.size() > 5000) throw new IllegalArgumentException("KML placemark limit");
            for (Placemark placemark : placemarks) {
                YXmlCodec.Node node = new YXmlCodec.Node("Placemark", Collections.emptyMap());
                if (!placemark.name().isEmpty()) node.addChild(new YXmlCodec.Node("name", Collections.emptyMap()).appendText(placemark.name()));
                if (!placemark.description().isEmpty()) node.addChild(new YXmlCodec.Node("description", Collections.emptyMap()).appendText(placemark.description()));
                YXmlCodec.Node point = new YXmlCodec.Node("Point", Collections.emptyMap());
                point.addChild(new YXmlCodec.Node("coordinates", Collections.emptyMap())
                    .appendText(Double.toString(placemark.longitude()) + "," + Double.toString(placemark.latitude()) + ",0"));
                node.addChild(point);
                document.addChild(node);
            }
        }
        root.addChild(document);
        return YXmlCodec.document(root);
    }
}
