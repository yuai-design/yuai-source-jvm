package design.yuai.source;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Output port target descriptor passed to the Yuai VM (`port`, `form`, `scheme`, `width`, `capabilities`).
 */
public final class YuaiTarget {
    private final String port;
    private final String form;
    private final String scheme;
    private final int width;
    private final List<String> capabilities;

    public YuaiTarget(String port, String form, String scheme, int width, List<String> capabilities) {
        this.port = port;
        this.form = form;
        this.scheme = scheme;
        this.width = width;
        this.capabilities = capabilities == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(capabilities);
    }

    public String getPort() { return port; }
    public String getForm() { return form; }
    public String getScheme() { return scheme; }
    public int getWidth() { return width; }
    public List<String> getCapabilities() { return capabilities; }

    public YuaiTarget withScheme(String newScheme) {
        return new YuaiTarget(port, form, newScheme, width, capabilities);
    }

    public YuaiTarget withWidth(int newWidth) {
        return new YuaiTarget(port, form, scheme, newWidth, capabilities);
    }

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("port", port);
        m.put("form", form);
        m.put("scheme", scheme);
        m.put("width", width);
        m.put("capabilities", capabilities);
        return YuaiJson.stringify(m);
    }

    public static YuaiTarget jvmServer() {
        return new YuaiTarget("web", "desktop", "light", 1280, List.of("hover", "pointer", "rich_layout"));
    }
}
