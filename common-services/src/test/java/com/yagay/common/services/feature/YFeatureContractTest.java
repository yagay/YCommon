package com.yagay.common.services.feature;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import org.junit.Test;

public class YFeatureContractTest {
    @Test public void descriptorValidatesAndCopiesMetadata() {
        LinkedHashSet<String> capabilities = new LinkedHashSet<>(Arrays.asList("root", "network"));
        YFeatureDescriptor descriptor = new YFeatureDescriptor("com.example.feature", "  Feature  ",
                " 1.0.0 ", capabilities);
        capabilities.add("later");
        assertEquals("com.example.feature", descriptor.id());
        assertEquals("Feature", descriptor.name());
        assertEquals("1.0.0", descriptor.version());
        assertEquals(2, descriptor.capabilities().size());
        assertTrue(descriptor.hasCapability("root"));
        assertFalse(descriptor.hasCapability("later"));
        assertFalse(descriptor.hasCapability(null));
        assertThrows(UnsupportedOperationException.class, () -> descriptor.capabilities().add("x"));
    }

    @Test public void descriptorRejectsInvalidMetadata() {
        assertThrows(IllegalArgumentException.class, () -> new YFeatureDescriptor("Bad", "Feature", "1"));
        assertThrows(IllegalArgumentException.class, () -> new YFeatureDescriptor("feature", "  ", "1"));
        assertThrows(IllegalArgumentException.class, () -> new YFeatureDescriptor("feature", "Feature", ""));
        assertThrows(IllegalArgumentException.class, () -> new YFeatureDescriptor("feature", "Feature", "1",
                Collections.singleton("Bad")));
        LinkedHashSet<String> tooMany = new LinkedHashSet<>();
        for (int i = 0; i < 33; i++) tooMany.add("cap" + i);
        assertThrows(IllegalArgumentException.class, () -> new YFeatureDescriptor("feature", "Feature", "1", tooMany));
    }

    @Test public void featureDefaultsAreConservative() throws Exception {
        YFeature feature = new YFeature() {
            @Override public YFeatureDescriptor descriptor() {
                return new YFeatureDescriptor("sample", "Sample", "1");
            }

            @Override public AutoCloseable attach(YFeatureHost host) {
                return () -> {};
            }
        };
        assertEquals("", feature.backupData());
        assertEquals("", feature.diagnosticSnapshot());
        assertThrows(UnsupportedOperationException.class, () -> feature.restoreData("{}"));
    }
}
