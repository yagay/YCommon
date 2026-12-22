package com.yagay.common.sdk.plugin;

import java.util.*;

/** Host/peer policy owned by the consuming app, independent of the installed project catalog.
 * Authorization also requires Android signature verification; declarations never grant privileges. */
public record YPluginIntegrationPolicy(List<String> hosts, List<String> peers, boolean localeHost) {
    public static final String AUTO_HOST_METADATA = "com.yagay.ycommon.AUTO_HOST_DISCOVERY";
    public static final String HOSTS_METADATA = "com.yagay.ycommon.HOST_PACKAGES";
    public static final String PEERS_METADATA = "com.yagay.ycommon.EVENT_PEERS";
    public static final String LOCALE_HOST_METADATA = "com.yagay.ycommon.LOCALE_HOST";

    public YPluginIntegrationPolicy {
        hosts = validated(hosts);
        peers = validated(peers);
    }

    private static List<String> validated(List<String> values) {
        Objects.requireNonNull(values);
        if (values.size() > 64) throw new IllegalArgumentException("package limit");
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (!YPluginProtocol.validPackage(value) || !unique.add(value))
                throw new IllegalArgumentException("invalid or duplicate package");
        }
        return Collections.unmodifiableList(new ArrayList<>(unique));
    }

    public static List<String> parsePackages(String value) {
        if (value == null || value.trim().isEmpty()) return Collections.emptyList();
        if (value.length() > 16384) throw new IllegalArgumentException("package list");
        List<String> out = new ArrayList<>();
        for (String item : value.split(",", -1)) out.add(item.trim());
        return validated(out);
    }

    public boolean acceptsHost(String pkg) { return hosts.contains(pkg); }

    /** Legacy v1 defaults are retained only for pre-0.9 manifests without host declarations. */
    public static YPluginIntegrationPolicy legacy(String ownPackage) {
        return new YPluginIntegrationPolicy(Arrays.asList(YPluginProtocol.HOST, YPluginProtocol.PREVIEW_HOST),
            Collections.emptyList(), YPluginProtocol.hostPackage(ownPackage));
    }

    public static YPluginIntegrationPolicy standalone() {
        return new YPluginIntegrationPolicy(Collections.emptyList(), Collections.emptyList(), false);
    }
}
