package design.yuai.source;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable rendered node produced by `YuaiHost.treeSnapshot()` for native JVM/Android UI drivers.
 */
public final class YuaiNode {
    private final long id;
    private final String kind;
    private final String tag;
    private final String text;
    private final String styleId;
    private final List<String> extraStyleIds;
    private final Map<String, String> styleProps;
    private final Map<String, String> attrs;
    private final Map<String, Object> props;
    private final List<String> events;
    private final List<YuaiNode> children;

    public YuaiNode(
            long id,
            String kind,
            String tag,
            String text,
            String styleId,
            List<String> extraStyleIds,
            Map<String, String> styleProps,
            Map<String, String> attrs,
            Map<String, Object> props,
            List<String> events,
            List<YuaiNode> children
    ) {
        this.id = id;
        this.kind = kind;
        this.tag = tag;
        this.text = text;
        this.styleId = styleId;
        this.extraStyleIds = extraStyleIds;
        this.styleProps = styleProps;
        this.attrs = attrs;
        this.props = props;
        this.events = events;
        this.children = children;
    }

    public long getId() { return id; }
    public String getKind() { return kind; }
    public String getTag() { return tag; }
    public String getText() { return text; }
    public String getStyleId() { return styleId; }
    public List<String> getExtraStyleIds() { return extraStyleIds; }
    public Map<String, String> getStyleProps() { return styleProps; }
    public Map<String, String> getAttrs() { return attrs; }
    public Map<String, Object> getProps() { return props; }
    public List<String> getEvents() { return events; }
    public List<YuaiNode> getChildren() { return children; }

    public boolean isText() { return "text".equals(kind); }
    public boolean hasEvent(String eventName) { return events.contains(eventName); }

    public String inlineText() {
        if (isText()) return text == null ? "" : text;
        StringBuilder sb = new StringBuilder();
        for (YuaiNode child : children) {
            String t = child.inlineText();
            if (!t.isEmpty()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(t);
            }
        }
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    public static YuaiNode fromMap(Map<String, Object> m) {
        long id = m.get("id") instanceof Number n ? n.longValue() : 0L;
        String kind = m.get("kind") instanceof String s ? s : "element";
        String tag = m.get("tag") instanceof String s ? s : null;
        String text = m.get("text") instanceof String s ? s : null;
        String styleId = m.get("style_id") instanceof String s ? s : null;
        List<String> extraStyleIds = toStringList(m.get("extra_style_ids"));
        Map<String, String> styleProps = toStringMap(m.get("style_props"));
        Map<String, String> attrs = toStringMap(m.get("attrs"));
        Map<String, Object> props = m.get("props") instanceof Map<?, ?> pm
                ? Collections.unmodifiableMap((Map<String, Object>) pm)
                : Collections.emptyMap();
        List<String> events = toStringList(m.get("events"));
        List<YuaiNode> children = new ArrayList<>();
        if (m.get("children") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> cm) {
                    children.add(fromMap((Map<String, Object>) cm));
                }
            }
        }
        return new YuaiNode(
                id,
                kind,
                tag,
                text,
                styleId,
                extraStyleIds,
                styleProps,
                attrs,
                props,
                events,
                Collections.unmodifiableList(children)
        );
    }

    static List<String> toStringList(Object raw) {
        if (!(raw instanceof List<?> list)) return Collections.emptyList();
        List<String> out = new ArrayList<>(list.size());
        for (Object o : list) {
            if (o != null) out.add(String.valueOf(o));
        }
        return Collections.unmodifiableList(out);
    }

    static Map<String, String> toStringMap(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) return Collections.emptyMap();
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                out.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
        }
        return Collections.unmodifiableMap(out);
    }
}
