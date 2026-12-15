package design.yuai.source;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Complete snapshot of the VM's rendered UI tree, resolved theme tokens, static + state styles,
 * and active ambient host listeners parsed from `yuai_vm_tree_json`.
 */
public final class TreeSnapshot {
    public record Listener(String listenerId, String kind, String spec) {}

    private final List<YuaiNode> nodes;
    private final Map<String, Map<String, String>> styles;
    private final Map<String, Map<String, Map<String, String>>> styleStates;
    private final Map<String, String> theme;
    private final List<Listener> activeListeners;

    public TreeSnapshot(
            List<YuaiNode> nodes,
            Map<String, Map<String, String>> styles,
            Map<String, Map<String, Map<String, String>>> styleStates,
            Map<String, String> theme,
            List<Listener> activeListeners
    ) {
        this.nodes = nodes;
        this.styles = styles;
        this.styleStates = styleStates;
        this.theme = theme;
        this.activeListeners = activeListeners;
    }

    public List<YuaiNode> getNodes() { return nodes; }
    public Map<String, Map<String, String>> getStyles() { return styles; }
    public Map<String, Map<String, Map<String, String>>> getStyleStates() { return styleStates; }
    public Map<String, String> getTheme() { return theme; }
    public List<Listener> getActiveListeners() { return activeListeners; }

    /**
     * Merge base style class, extra composed style classes, and dynamic style properties for a node.
     */
    public Map<String, String> resolveStyles(YuaiNode node) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (node.getStyleId() != null) {
            Map<String, String> base = styles.get(node.getStyleId());
            if (base != null) merged.putAll(base);
        }
        for (String extra : node.getExtraStyleIds()) {
            Map<String, String> base = styles.get(extra);
            if (base != null) merged.putAll(base);
        }
        for (Map.Entry<String, String> e : node.getStyleProps().entrySet()) {
            String key = e.getKey();
            int idx = key.lastIndexOf("--");
            String propName = idx >= 0 ? key.substring(idx + 2) : key;
            merged.put(propName, e.getValue());
        }
        return merged;
    }

    /**
     * Resolve interactive state overrides (e.g. `"pressed"`, `"hover"`, `"focus"`, `"disabled"`).
     */
    public Map<String, String> resolveStateStyles(YuaiNode node, String state) {
        Map<String, String> merged = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>();
        if (node.getStyleId() != null) ids.add(node.getStyleId());
        ids.addAll(node.getExtraStyleIds());
        for (String sid : ids) {
            Map<String, Map<String, String>> byState = styleStates.get(sid);
            if (byState != null) {
                Map<String, String> props = byState.get(state);
                if (props != null) merged.putAll(props);
            }
        }
        return merged;
    }

    @SuppressWarnings("unchecked")
    public static TreeSnapshot fromJson(String json) {
        Map<String, Object> root = YuaiJson.parseObject(json);

        List<YuaiNode> nodes = new ArrayList<>();
        if (root.get("nodes") instanceof List<?> rawNodes) {
            for (Object o : rawNodes) {
                if (o instanceof Map<?, ?> m) {
                    nodes.add(YuaiNode.fromMap((Map<String, Object>) m));
                }
            }
        }

        Map<String, Map<String, String>> styles = new LinkedHashMap<>();
        if (root.get("styles") instanceof Map<?, ?> rawStyles) {
            for (Map.Entry<?, ?> e : rawStyles.entrySet()) {
                styles.put(String.valueOf(e.getKey()), YuaiNode.toStringMap(e.getValue()));
            }
        }

        Map<String, Map<String, Map<String, String>>> styleStates = new LinkedHashMap<>();
        if (root.get("style_states") instanceof Map<?, ?> rawStates) {
            for (Map.Entry<?, ?> e : rawStates.entrySet()) {
                if (e.getValue() instanceof Map<?, ?> perState) {
                    Map<String, Map<String, String>> stateMap = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> se : perState.entrySet()) {
                        stateMap.put(String.valueOf(se.getKey()), YuaiNode.toStringMap(se.getValue()));
                    }
                    styleStates.put(String.valueOf(e.getKey()), Collections.unmodifiableMap(stateMap));
                }
            }
        }

        Map<String, String> theme = YuaiNode.toStringMap(root.get("theme"));

        List<Listener> listeners = new ArrayList<>();
        if (root.get("active_listeners") instanceof List<?> rawListeners) {
            for (Object o : rawListeners) {
                if (o instanceof Map<?, ?> lm) {
                    listeners.add(new Listener(
                            lm.get("listener_id") instanceof String s ? s : "",
                            lm.get("kind") instanceof String s ? s : "",
                            lm.get("spec") instanceof String s ? s : null
                    ));
                }
            }
        }

        return new TreeSnapshot(
                Collections.unmodifiableList(nodes),
                Collections.unmodifiableMap(styles),
                Collections.unmodifiableMap(styleStates),
                theme,
                Collections.unmodifiableList(listeners)
        );
    }

    public static TreeSnapshot empty() {
        return new TreeSnapshot(
                Collections.emptyList(),
                Collections.emptyMap(),
                Collections.emptyMap(),
                Collections.emptyMap(),
                Collections.emptyList()
        );
    }
}
