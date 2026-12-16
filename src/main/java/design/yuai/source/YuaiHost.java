package design.yuai.source;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Pure JVM / Android source host driving the Yuai bytecode VM via JNI (`libyuai_jni`).
 * Dispatches queries, streams, and commands against registered {@link SourceBinding}s
 * with zero UI toolkit dependencies.
 */
public final class YuaiHost implements AutoCloseable {
    private final byte[] bundleBytes;
    private final Map<String, SourceBinding> sources;
    private final CopyOnWriteArrayList<Consumer<TreeSnapshot>> listeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<Consumer<String>> routeListeners = new CopyOnWriteArrayList<>();
    private long handle;
    private volatile TreeSnapshot currentSnapshot = TreeSnapshot.empty();

    public YuaiHost(
            byte[] bundleBytes,
            YuaiRoute route,
            YuaiTarget target,
            Map<String, SourceBinding> sources
    ) {
        NativeBridge.ensureLoaded();
        this.bundleBytes = bundleBytes;
        this.sources = sources == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(sources));
        String[] outBatch = new String[1];
        this.handle = NativeBridge.vmInitWithTarget(
                bundleBytes,
                (route != null ? route : new YuaiRoute("/")).toJson(),
                (target != null ? target : YuaiTarget.jvmServer()).toJson(),
                outBatch
        );
        if (this.handle == 0L) {
            throw new IllegalStateException("Failed to initialize Yuai VM from .ybc bundle");
        }
        if (outBatch[0] != null) {
            resolveBatch(outBatch[0]);
        }
        syncTree();
    }

    public static byte[] compileSource(String source) {
        NativeBridge.ensureLoaded();
        byte[] bytes = NativeBridge.compile(source.getBytes(StandardCharsets.UTF_8));
        if (bytes == null) {
            throw new IllegalArgumentException("Failed to compile Yuai source");
        }
        return bytes;
    }

    public static byte[] signSnapshot(byte[] snapshotBytes, byte[] secretBytes) {
        NativeBridge.ensureLoaded();
        byte[] signed = NativeBridge.snapshotSign(snapshotBytes, secretBytes);
        if (signed == null) {
            throw new IllegalStateException("Failed to sign Yuai VM snapshot");
        }
        return signed;
    }

    public static byte[] verifySnapshot(byte[] signedBytes, byte[] secretBytes) {
        NativeBridge.ensureLoaded();
        byte[] verified = NativeBridge.snapshotVerify(signedBytes, secretBytes);
        if (verified == null) {
            throw new IllegalStateException("Yuai VM snapshot signature verification failed");
        }
        return verified;
    }

    public TreeSnapshot getSnapshot() {
        return currentSnapshot;
    }

    public void addSnapshotListener(Consumer<TreeSnapshot> listener) {
        listeners.add(listener);
    }

    public void removeSnapshotListener(Consumer<TreeSnapshot> listener) {
        listeners.remove(listener);
    }

    public void addRouteListener(Consumer<String> listener) {
        routeListeners.add(listener);
    }

    public synchronized void sendUserEvent(long nodeId, String event, Object payload) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("type", "user_event");
        ev.put("node_id", nodeId);
        ev.put("event", event);
        ev.put("payload", payload);
        dispatchRaw(YuaiJson.stringify(ev));
    }

    public synchronized void sendHostEvent(String listenerId, Object payload) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("type", "host_event");
        ev.put("listener_id", listenerId);
        ev.put("payload", payload);
        dispatchRaw(YuaiJson.stringify(ev));
    }

    public synchronized void pushStreamDelta(String demandId, String op, Object value) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("type", "stream_delta");
        ev.put("demand_id", demandId);
        ev.put("op", op);
        ev.put("value", value);
        dispatchRaw(YuaiJson.stringify(ev));
    }

    public synchronized void setTarget(YuaiTarget target) {
        ensureOpen();
        String batch = NativeBridge.vmSetTarget(handle, target.toJson());
        if (batch != null) {
            resolveBatch(batch);
        }
        syncTree();
    }

    public synchronized void navigate(YuaiRoute route) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("type", "route_changed");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("path", route.getPath());
        r.put("params", route.getParams());
        ev.put("route", r);
        dispatchRaw(YuaiJson.stringify(ev));
    }

    public synchronized byte[] saveSnapshot() {
        ensureOpen();
        return NativeBridge.vmSnapshot(handle);
    }

    public synchronized void restoreSnapshot(byte[] snapshotBytes) {
        ensureOpen();
        long restored = NativeBridge.vmRestore(bundleBytes, snapshotBytes);
        if (restored == 0L) {
            throw new IllegalStateException("Failed to restore Yuai VM snapshot");
        }
        NativeBridge.vmFree(handle);
        handle = restored;
        syncTree();
    }

    public synchronized String statsJson() {
        ensureOpen();
        return NativeBridge.vmStatsJson(handle);
    }

    /**
     * `yuai-wire/v1` Server -> Client VM handoff envelope (defaults to mode `"hydrate"`).
     */
    public synchronized HandoffEnvelope handoff(byte[] secret, String bundleUrl, String bridgeUrl) {
        return handoff(secret, bundleUrl, bridgeUrl, "hydrate");
    }

    /**
     * `yuai-wire/v1` Server -> Client VM handoff envelope.
     * Snapshots the live VM, signs with `snapshotSign`, base64-encodes, and returns {@link HandoffEnvelope}.
     */
    public synchronized HandoffEnvelope handoff(
            byte[] secret,
            String bundleUrl,
            String bridgeUrl,
            String mode
    ) {
        byte[] raw = saveSnapshot();
        byte[] signed = signSnapshot(raw, secret);
        String b64 = Base64.getEncoder().encodeToString(signed);
        return new HandoffEnvelope(bundleUrl, b64, bridgeUrl, mode);
    }

    /**
     * `yuai-wire/v1` Source Bridge batch handler (`POST <bridge_url>`).
     * Accepts a {@link List} of request maps, a {@link Map} with a `"requests"` key, or a JSON {@link String}.
     * Returns a map `{ "responses": [...] }`.
     */
    public Map<String, Object> handleBridgeBatch(Object requestsOrEnvelope) {
        return handleBridgeBatch(this.sources, requestsOrEnvelope);
    }

    /**
     * `yuai-wire/v1` Source Bridge JSON handler (`POST <bridge_url>`).
     */
    public String handleBridgeBatchJson(String requestJson) {
        return YuaiJson.stringify(handleBridgeBatch(this.sources, requestJson));
    }

    /**
     * Stateless `yuai-wire/v1` Source Bridge batch handler against registered {@link SourceBinding}s.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> handleBridgeBatch(
            Map<String, SourceBinding> sources,
            Object requestsOrEnvelope
    ) {
        Object parsed = requestsOrEnvelope instanceof String s
                ? YuaiJson.parse(s)
                : requestsOrEnvelope;

        List<?> requests;
        if (parsed instanceof List<?> list) {
            requests = list;
        } else if (parsed instanceof Map<?, ?> map && map.get("requests") instanceof List<?> list) {
            requests = list;
        } else {
            requests = Collections.emptyList();
        }

        List<Map<String, Object>> responses = new ArrayList<>();
        for (Object item : requests) {
            if (!(item instanceof Map<?, ?> req)) continue;
            String op = req.get("op") != null ? String.valueOf(req.get("op")) : "";

            if ("subscribe".equals(op) || "refresh".equals(op)) {
                String demandId = req.get("demand_id") != null ? String.valueOf(req.get("demand_id")) : "";
                String source = req.get("source") != null ? String.valueOf(req.get("source")) : "";
                String query = req.get("query") != null ? String.valueOf(req.get("query")) : "";
                Map<String, Object> args = req.get("args") instanceof Map<?, ?> am
                        ? (Map<String, Object>) am
                        : Collections.emptyMap();

                SourceBinding binding = sources != null ? sources.get(source) : null;
                SourceBinding.Handler fn = null;
                if (binding != null) {
                    fn = binding.getQueries().get(query);
                    if (fn == null) {
                        fn = binding.getStreams().get(query);
                    }
                }

                boolean ok;
                Object val;
                if (fn == null) {
                    ok = false;
                    val = "Unbound query " + source + "." + query;
                } else {
                    try {
                        val = fn.handle(args);
                        ok = true;
                    } catch (Exception ex) {
                        ok = false;
                        val = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    }
                }

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("type", "data_result");
                resp.put("demand_id", demandId);
                resp.put("ok", ok);
                resp.put("value", val);
                responses.add(resp);
            } else if ("command".equals(op)) {
                long cmdId = req.get("command_id") instanceof Number n ? n.longValue() : 0L;
                String source = req.get("source") != null ? String.valueOf(req.get("source")) : "";
                String command = req.get("command") != null ? String.valueOf(req.get("command")) : "";
                Map<String, Object> args = req.get("args") instanceof Map<?, ?> am
                        ? (Map<String, Object>) am
                        : Collections.emptyMap();

                SourceBinding binding = sources != null ? sources.get(source) : null;
                SourceBinding.Handler fn = binding != null ? binding.getCommands().get(command) : null;

                boolean ok;
                Object val;
                if (fn == null) {
                    ok = false;
                    val = "Unbound command " + source + "." + command;
                } else {
                    try {
                        val = fn.handle(args);
                        ok = true;
                    } catch (Exception ex) {
                        ok = false;
                        val = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    }
                }

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("type", "command_result");
                resp.put("command_id", cmdId);
                resp.put("ok", ok);
                resp.put("value", val);
                responses.add(resp);
            }
            // `unsubscribe` produces no wire response.
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("responses", responses);
        return out;
    }

    private void dispatchRaw(String inputJson) {
        ensureOpen();
        String batch = NativeBridge.vmDispatch(handle, inputJson);
        if (batch != null) {
            resolveBatch(batch);
        }
        syncTree();
    }

    @SuppressWarnings("unchecked")
    private void resolveBatch(String initialBatchJson) {
        String currentJson = initialBatchJson;
        for (int round = 0; round < 8; round++) {
            Map<String, Object> batch = YuaiJson.parseObject(currentJson);

            // Emit navigation operations requested by Route.go(...)
            if (batch.get("routes") instanceof List<?> routes) {
                for (Object ro : routes) {
                    if (ro instanceof Map<?, ?> rm && rm.get("path") instanceof String path) {
                        for (Consumer<String> rl : routeListeners) {
                            rl.accept(path);
                        }
                    }
                }
            }

            String nextJson = null;

            // 1. Execute outbound commands
            if (batch.get("commands") instanceof List<?> commands && !commands.isEmpty()) {
                for (Object co : commands) {
                    if (!(co instanceof Map<?, ?> cmd)) continue;
                    long cmdId = cmd.get("command_id") instanceof Number n ? n.longValue() : 0L;
                    String source = String.valueOf(cmd.get("source"));
                    String command = String.valueOf(cmd.get("command"));
                    Map<String, Object> args = cmd.get("args") instanceof Map<?, ?> am
                            ? (Map<String, Object>) am
                            : Collections.emptyMap();

                    SourceBinding binding = sources.get(source);
                    SourceBinding.Handler fn = binding != null ? binding.getCommands().get(command) : null;
                    boolean ok;
                    Object val;
                    if (fn == null) {
                        ok = false;
                        val = "Unbound command " + source + "." + command;
                    } else {
                        try {
                            val = fn.handle(args);
                            ok = true;
                        } catch (Exception ex) {
                            ok = false;
                            val = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                        }
                    }
                    Map<String, Object> reply = new LinkedHashMap<>();
                    reply.put("type", "command_result");
                    reply.put("command_id", cmdId);
                    reply.put("ok", ok);
                    reply.put("value", val);
                    nextJson = NativeBridge.vmDispatch(handle, YuaiJson.stringify(reply));
                }
            }

            // 2. Fulfill subscribe / refresh demands
            if (batch.get("demands") instanceof List<?> demands && !demands.isEmpty()) {
                for (Object dObj : demands) {
                    if (!(dObj instanceof Map<?, ?> d)) continue;
                    String op = String.valueOf(d.get("op"));
                    if (!"subscribe".equals(op) && !"refresh".equals(op)) continue;

                    String demandId = String.valueOf(d.get("demand_id"));
                    String kind = String.valueOf(d.get("kind"));
                    String source = String.valueOf(d.get("source"));
                    String query = String.valueOf(d.get("query"));
                    Map<String, Object> args = d.get("args") instanceof Map<?, ?> am
                            ? (Map<String, Object>) am
                            : Collections.emptyMap();

                    SourceBinding binding = sources.get(source);
                    SourceBinding.Handler fn = null;
                    if (binding != null) {
                        if ("stream".equals(kind)) {
                            fn = binding.getStreams().getOrDefault(query, binding.getQueries().get(query));
                        } else {
                            fn = binding.getQueries().get(query);
                        }
                    }
                    if (fn == null) continue;

                    boolean ok;
                    Object val;
                    try {
                        val = fn.handle(args);
                        ok = true;
                    } catch (Exception ex) {
                        ok = false;
                        val = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    }
                    Map<String, Object> reply = new LinkedHashMap<>();
                    reply.put("type", "data_result");
                    reply.put("demand_id", demandId);
                    reply.put("ok", ok);
                    reply.put("value", val);
                    nextJson = NativeBridge.vmDispatch(handle, YuaiJson.stringify(reply));
                }
            }

            if (nextJson == null) break;
            currentJson = nextJson;
        }
    }

    private void syncTree() {
        String json = NativeBridge.vmTreeJson(handle);
        if (json == null) return;
        TreeSnapshot snap = TreeSnapshot.fromJson(json);
        this.currentSnapshot = snap;
        for (Consumer<TreeSnapshot> l : listeners) {
            l.accept(snap);
        }
    }

    private void ensureOpen() {
        if (handle == 0L) {
            throw new IllegalStateException("YuaiHost has already been closed");
        }
    }

    @Override
    public synchronized void close() {
        if (handle != 0L) {
            NativeBridge.vmFree(handle);
            handle = 0L;
        }
    }
}
