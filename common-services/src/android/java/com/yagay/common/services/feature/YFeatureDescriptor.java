package com.yagay.common.services.feature;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** Stable metadata for an app feature attached through [YFeatureHost]. */
public record YFeatureDescriptor(String id, String name, String version, Set<String> capabilities) {
    public YFeatureDescriptor {
        if (id == null || !id.matches("[a-z][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("feature id");
        if (name == null || name.trim().isEmpty() || name.length() > 100)
            throw new IllegalArgumentException("feature name");
        if (version == null || version.trim().isEmpty() || version.length() > 64)
            throw new IllegalArgumentException("feature version");
        Set<String> copy = new LinkedHashSet<>();
        if (capabilities != null) {
            if (capabilities.size() > 32) throw new IllegalArgumentException("feature capability limit");
            for (String capability : capabilities) {
                if (capability == null || !capability.matches("[a-z][a-z0-9_.-]{0,63}"))
                    throw new IllegalArgumentException("feature capability");
                copy.add(capability);
            }
        }
        capabilities = Collections.unmodifiableSet(copy);
        name = name.trim();
        version = version.trim();
    }

    public YFeatureDescriptor(String id, String name, String version) {
        this(id, name, version, Collections.emptySet());
    }

    public boolean hasCapability(String capability) {
        return capability != null && capabilities.contains(capability);
    }
}
