package com.yagay.common.services.feature;

/** Attachable app feature. attach() returns the lifetime handle owned by the host. */
public interface YFeature {
    YFeatureDescriptor descriptor();

    AutoCloseable attach(YFeatureHost host) throws Exception;

    default String backupData() throws Exception {
        return "";
    }

    default void restoreData(String backup) throws Exception {
        throw new UnsupportedOperationException("backup restore not implemented");
    }

    default String diagnosticSnapshot() {
        return "";
    }
}
