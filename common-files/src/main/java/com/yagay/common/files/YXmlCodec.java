package com.yagay.common.files;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Secure SAX XML parser/tree builder: DTDs and external entities are disabled, with bounded depth,
 * element count, attribute count and text size. Suitable for OPML/GPX/KML and small config documents. */
public final class YXmlCodec {
    public static final int MAX_INPUT_CHARS = 8 * 1024 * 1024;
    public static final int MAX_DEPTH = 64;
    public static final int MAX_NODES = 20_000;
    public static final int MAX_ATTRIBUTES = 64;
    public static final int MAX_TEXT_CHARS = 1024 * 1024;

    public static final class Node {
        private final String name;
        private final Map<String, String> attributes;
        private final List<Node> children;
        private final StringBuilder text = new StringBuilder();

        public Node(String name, Map<String, String> attributes) {
            if (name == null || name.isEmpty() || name.length() > 128) throw new IllegalArgumentException("element name");
            this.name = name;
            this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes == null ? Collections.emptyMap() : attributes));
            this.children = new ArrayList<>();
        }

        public Node addChild(Node child) {
            if (child == null) throw new IllegalArgumentException("child");
            if (children.size() >= MAX_NODES) throw new IllegalStateException("XML node limit");
            children.add(child);
            return this;
        }

        public Node appendText(String value) {
            if (value != null) text.append(value);
            return this;
        }

        public String name() { return name; }
        public Map<String, String> attributes() { return attributes; }
        public List<Node> children() { return Collections.unmodifiableList(children); }
        public String text() { return text.toString(); }
        public String trimmedText() { return text.toString().trim(); }
        public String attribute(String key) { return key == null ? null : attributes.get(key); }

        public List<Node> children(String childName) {
            List<Node> out = new ArrayList<>();
            for (Node child : children) if (child.name.equals(childName)) out.add(child);
            return Collections.unmodifiableList(out);
        }

        public Node child(String childName) {
            for (Node child : children) if (child.name.equals(childName)) return child;
            return null;
        }
    }

    private YXmlCodec() {}

    public static Node parse(String xml) throws IOException {
        if (xml == null) throw new IllegalArgumentException("XML text");
        if (xml.length() > MAX_INPUT_CHARS) throw new IOException("XML size limit");
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setValidating(false);
            factory.setXIncludeAware(false);
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            setFeature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
            javax.xml.parsers.SAXParser parser = factory.newSAXParser();
            javax.xml.parsers.SAXParser sax = parser;
            sax.getXMLReader().setEntityResolver(new EntityResolver() {
                @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException {
                    throw new SAXException("external entity disabled");
                }
            });
            final Node[] root = {null};
            final List<Node> stack = new ArrayList<>();
            final int[] nodes = {0};
            sax.parse(new InputSource(new StringReader(xml)), new DefaultHandler() {
                @Override public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
                    String name = qName == null || qName.isEmpty() ? localName : qName;
                    if (name == null || name.isEmpty() || name.length() > 128) throw new SAXException("invalid element name");
                    if (++nodes[0] > MAX_NODES) throw new SAXException("XML node limit");
                    if (stack.size() >= MAX_DEPTH) throw new SAXException("XML depth limit");
                    if (attributes != null && attributes.getLength() > MAX_ATTRIBUTES) throw new SAXException("XML attribute limit");
                    Map<String, String> attrs = new LinkedHashMap<>();
                    if (attributes != null) {
                        for (int i = 0; i < attributes.getLength(); i++) {
                            String key = attributes.getQName(i);
                            String value = attributes.getValue(i);
                            if (key == null || key.length() > 128 || value == null || value.length() > 8192)
                                throw new SAXException("XML attribute limit");
                            attrs.put(key, value);
                        }
                    }
                    Node node = new Node(name, attrs);
                    if (stack.isEmpty()) {
                        if (root[0] != null) throw new SAXException("multiple XML roots");
                        root[0] = node;
                    } else {
                        stack.get(stack.size() - 1).children.add(node);
                    }
                    stack.add(node);
                }

                @Override public void characters(char[] ch, int start, int length) throws SAXException {
                    if (stack.isEmpty() || length <= 0) return;
                    Node node = stack.get(stack.size() - 1);
                    if (node.text.length() + length > MAX_TEXT_CHARS) throw new SAXException("XML text limit");
                    node.text.append(ch, start, length);
                }

                @Override public void endElement(String uri, String localName, String qName) throws SAXException {
                    if (stack.isEmpty()) throw new SAXException("invalid XML");
                    stack.remove(stack.size() - 1);
                }
            });
            if (root[0] == null) throw new IOException("empty XML");
            return root[0];
        } catch (SAXException | ParserConfigurationException | UnsupportedOperationException invalid) {
            throw new IOException("invalid XML", invalid);
        }
    }

    private static void setFeature(SAXParserFactory factory, String feature, boolean value) throws ParserConfigurationException {
        try { factory.setFeature(feature, value); }
        catch (ParserConfigurationException | org.xml.sax.SAXNotRecognizedException
               | org.xml.sax.SAXNotSupportedException | AbstractMethodError unsupported) {
            throw new ParserConfigurationException("required XML security feature unavailable: " + feature);
        }
    }

    public static String escape(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    public static String toXml(Node node) {
        if (node == null) throw new IllegalArgumentException("node");
        StringBuilder out = new StringBuilder();
        writeNode(node, out, 0);
        return out.toString();
    }

    public static String document(Node node) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml(node);
    }

    private static void writeNode(Node node, StringBuilder out, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("XML depth limit");
        out.append('<').append(node.name);
        for (Map.Entry<String, String> attr : node.attributes.entrySet()) {
            out.append(' ').append(attr.getKey()).append("=\"").append(escape(attr.getValue())).append('"');
        }
        String text = node.text();
        if (text.isEmpty() && node.children.isEmpty()) {
            out.append("/>");
            return;
        }
        out.append('>');
        if (!text.isEmpty()) out.append(escape(text));
        for (Node child : node.children) writeNode(child, out, depth + 1);
        out.append("</").append(node.name).append('>');
    }
}
