package design.yuai.source;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Route context provided by the host (`path` + `params`).
 */
public final class YuaiRoute {
    private final String path;
    private final Map<String, String> params;

    public YuaiRoute(String path) {
        this(path, Collections.emptyMap());
    }

    public YuaiRoute(String path, Map<String, String> params) {
        this.path = path == null ? "/" : path;
        this.params = params == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }

    public String getPath() { return path; }
    public Map<String, String> getParams() { return params; }

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", path);
        m.put("params", params);
        return YuaiJson.stringify(m);
    }
}
