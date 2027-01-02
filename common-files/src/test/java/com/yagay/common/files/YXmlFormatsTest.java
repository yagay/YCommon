package com.yagay.common.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class YXmlFormatsTest {
    @Test public void rejectsDoctypeAndExternalEntities() {
        assertThrows(IOException.class, () -> YXmlCodec.parse("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><x>&e;</x>"));
        assertThrows(IOException.class, () -> YXmlCodec.parse("<x><y></x>"));
        assertThrows(IOException.class, () -> YXmlCodec.parse("<x>" + "<a>".repeat(80) + "</a>".repeat(80) + "</x>"));
    }

    @Test public void opmlRoundTrip() throws Exception {
        YXmlFormats.Outline child = new YXmlFormats.Outline("Child", "https://example.test/feed.xml");
        YXmlFormats.Outline parent = new YXmlFormats.Outline("Parent", "Parent", "rss", "https://example.test/p.xml",
            "https://example.test", Collections.singletonList(child));
        String xml = YXmlFormats.writeOpml("Feeds", Collections.singletonList(parent));
        List<YXmlFormats.Outline> parsed = YXmlFormats.parseOpml(xml);
        assertEquals(1, parsed.size());
        assertEquals("Parent", parsed.get(0).text());
        assertEquals("Child", parsed.get(0).children().get(0).text());
        assertEquals("https://example.test/feed.xml", parsed.get(0).children().get(0).xmlUrl());
        assertTrue(xml.contains("<?xml"));
    }

    @Test public void gpxAndKmlRoundTrip() throws Exception {
        List<YXmlFormats.Waypoint> waypoints = Arrays.asList(
            new YXmlFormats.Waypoint(51.5, -0.12, "London", "Home"),
            new YXmlFormats.Waypoint(-33.86, 151.2, "Sydney", ""));
        String gpx = YXmlFormats.writeGpx("Trip", waypoints);
        List<YXmlFormats.Waypoint> parsed = YXmlFormats.parseGpx(gpx);
        assertEquals(2, parsed.size());
        assertEquals("London", parsed.get(0).name());
        assertEquals(51.5, parsed.get(0).latitude(), 0.000001);
        assertThrows(IOException.class, () -> YXmlFormats.parseGpx("<gpx><wpt lat=\"999\" lon=\"0\"/></gpx>"));

        List<YXmlFormats.Placemark> marks = Collections.singletonList(
            new YXmlFormats.Placemark("Point", "Desc", 10.5, 20.5));
        String kml = YXmlFormats.writeKml("Map", marks);
        List<YXmlFormats.Placemark> parsedKml = YXmlFormats.parseKml(kml);
        assertEquals(1, parsedKml.size());
        assertEquals("Point", parsedKml.get(0).name());
        assertEquals(10.5, parsedKml.get(0).latitude(), 0.000001);
        assertEquals(20.5, parsedKml.get(0).longitude(), 0.000001);
    }
}
