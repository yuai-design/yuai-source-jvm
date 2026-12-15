package design.yuai.source;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * External data source binding (queries, streams, commands) for Java & Kotlin hosts.
 * Zero UI framework dependencies — bind once and drive any Yuai target (Jetpack Compose, Web SSR, etc.).
 */
public final class SourceBinding {
    @FunctionalInterface
    public interface Handler {
        Object handle(Map<String, Object> args) throws Exception;
    }

    private final Map<String, Handler> queries = new LinkedHashMap<>();
    private final Map<String, Handler> streams = new LinkedHashMap<>();
    private final Map<String, Handler> commands = new LinkedHashMap<>();

    public SourceBinding query(String name, Handler handler) {
        queries.put(name, handler);
        return this;
    }

    public SourceBinding stream(String name, Handler handler) {
        streams.put(name, handler);
        return this;
    }

    public SourceBinding command(String name, Handler handler) {
        commands.put(name, handler);
        return this;
    }

    public Map<String, Handler> getQueries() { return Collections.unmodifiableMap(queries); }
    public Map<String, Handler> getStreams() { return Collections.unmodifiableMap(streams); }
    public Map<String, Handler> getCommands() { return Collections.unmodifiableMap(commands); }
}
