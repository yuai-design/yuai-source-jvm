package design.yuai.source;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server -> Client VM handoff envelope (`yuai-wire/v1`).
 */
public final class HandoffEnvelope {
    public static final int WIRE_VERSION = 1;

    private final int version;
    private final String bundleUrl;
    private final String bundleHash;
    private final String snapshot;
    private final String bridgeUrl;
    private final String mode;

    public HandoffEnvelope(
            String bundleUrl,
            String snapshot,
            String bridgeUrl,
            String mode
    ) {
        this(WIRE_VERSION, bundleUrl, null, snapshot, bridgeUrl, mode);
    }

    public HandoffEnvelope(
            int version,
            String bundleUrl,
            String bundleHash,
            String snapshot,
            String bridgeUrl,
            String mode
    ) {
        this.version = version;
        this.bundleUrl = bundleUrl;
        this.bundleHash = bundleHash;
        this.snapshot = snapshot;
        this.bridgeUrl = bridgeUrl;
        this.mode = (mode != null && !mode.isEmpty()) ? mode : "hydrate";
    }

    public int getVersion() { return version; }
    public String getBundleUrl() { return bundleUrl; }
    public String getBundleHash() { return bundleHash; }
    public String getSnapshot() { return snapshot; }
    public String getBridgeUrl() { return bridgeUrl; }
    public String getMode() { return mode; }

    public HandoffEnvelope withBundleHash(String bundleHash) {
        return new HandoffEnvelope(version, bundleUrl, bundleHash, snapshot, bridgeUrl, mode);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", version);
        map.put("bundle_url", bundleUrl);
        if (bundleHash != null) {
            map.put("bundle_hash", bundleHash);
        }
        map.put("snapshot", snapshot);
        map.put("bridge_url", bridgeUrl);
        map.put("mode", mode);
        return map;
    }

    public String toJson() {
        return YuaiJson.stringify(toMap());
    }
}
