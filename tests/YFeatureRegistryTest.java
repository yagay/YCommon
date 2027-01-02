package com.yagay.common.sdk.diagnostic;

public final class YFeatureRegistryTest {
    static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) {
        var registry = new YFeatureRegistry();
        var feature = registry.register(new YFeatureRegistry.Feature(
                "feed.filter", "推荐流过滤", "推荐流", "过滤已确认的推荐流卡片"));
        check(feature.id().equals("feed.filter"));
        check(registry.size() == 1);
        try {
            registry.register(new YFeatureRegistry.Feature("feed.filter", "dup", "", ""));
            throw new AssertionError();
        } catch (IllegalStateException expected) {
        }
        check(registry.update("feed.filter", YFeatureRegistry.State.INSTALLED, "HOOK_READY"));
        check(registry.record("feed.filter", true, 12));
        check(registry.record("feed.filter", false, 30));
        var snapshot = registry.get("feed.filter");
        check(snapshot != null);
        check(snapshot.state() == YFeatureRegistry.State.INSTALLED);
        check(snapshot.calls() == 2 && snapshot.errors() == 1);
        check(snapshot.lastDurationMs() == 30);
        check(snapshot.detailCode().equals("HOOK_READY"));
        var diagnostics = registry.diagnostics();
        check(diagnostics.get("feature.feed.filter.state").equals("INSTALLED"));
        check(diagnostics.get("feature.feed.filter.calls").equals("2"));
        check(diagnostics.get("feature.count").equals("1"));
        check(registry.setEnabled("feed.filter", false));
        check(registry.get("feed.filter").state() == YFeatureRegistry.State.DISABLED);
        check(registry.setEnabled("feed.filter", true));
        check(registry.get("feed.filter").state() == YFeatureRegistry.State.UNKNOWN);
        try {
            registry.update("feed.filter", YFeatureRegistry.State.FAILED, "secret user text");
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
        }
        try {
            new YFeatureRegistry.Feature("Bad Id", "x", "", "");
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
        }
        // Invalid diagnostic metadata must not partially commit state.
        check(registry.get("feed.filter").state() == YFeatureRegistry.State.UNKNOWN);
        long first = registry.beginEvidence("feed.filter");
        check(registry.evidence("feed.filter", first, YFeatureRegistry.EvidenceStage.DEFERRED, 1, "LOADING"));
        check(registry.evidence("feed.filter", first, YFeatureRegistry.EvidenceStage.REGISTERED, 1, "READY"));
        check(registry.evidenceSnapshot("feed.filter").stage() == YFeatureRegistry.EvidenceStage.REGISTERED);
        check(!registry.evidenceSnapshot("feed.filter").counts().containsKey(YFeatureRegistry.EvidenceStage.VERIFIED));
        check(registry.evidence("feed.filter", first, YFeatureRegistry.EvidenceStage.VERIFIED, 1, "UI_REMOVED"));
        check(registry.evidenceSnapshot("feed.filter").counts().get(YFeatureRegistry.EvidenceStage.VERIFIED) == 1L);
        registry.setEnabled("feed.filter", false);
        check(!registry.evidence("feed.filter", first, YFeatureRegistry.EvidenceStage.FAILED, 1, "OLD"));
        check(!registry.update("feed.filter", YFeatureRegistry.State.INSTALLED, "OLD"));
        registry.setEnabled("feed.filter", true);
        long second=registry.beginEvidence("feed.filter");
        check(second!=first);
        check(!registry.evidence("feed.filter", first, YFeatureRegistry.EvidenceStage.VERIFIED, 1, "OLD"));
        check(registry.evidenceSnapshot("feed.filter").counts().isEmpty());
        check(registry.remove("feed.filter"));
        check(registry.get("feed.filter") == null);
        for (int i = 0; i < 256; i++) {
            registry.register(new YFeatureRegistry.Feature("feature." + i, "f", "g", ""));
        }
        try {
            registry.register(new YFeatureRegistry.Feature("feature.overflow", "f", "g", ""));
            throw new AssertionError();
        } catch (IllegalStateException expected) {
        }
        registry.clear();
        check(registry.size() == 0);
        System.out.println("YFeatureRegistryTest passed");
    }
}
