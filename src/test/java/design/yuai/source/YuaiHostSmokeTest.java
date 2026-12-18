package design.yuai.source;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class YuaiHostSmokeTest {
    private static Long findTag(List<YuaiNode> nodes, String tag) {
        for (YuaiNode n : nodes) {
            if (tag.equals(n.getTag())) {
                return n.getId();
            }
            Long child = findTag(n.getChildren(), tag);
            if (child != null) {
                return child;
            }
        }
        return null;
    }

    @Test
    void endToEndHostSigningHandoffAndBridgeBatch() {
        String src = """
                use generic.*
                source Greeter {
                  query greeting(name: String) : String
                  command rename(next: String) : Result(String, String) invalidates [greeting]
                }

                component Main {
                  fun render {
                    <Column>
                      {when Greeter.greeting(name: "JVM") {
                        Ready(msg) => <Text>{msg}</Text>
                      }}
                      <Button onClick={Greeter.rename(next: "Kotlin")}>"Rename"</Button>
                    </Column>
                  }
                }
                """;

        byte[] bundle = YuaiHost.compileSource(src);
        assertTrue(bundle.length > 0, "compiled bundle should be non-empty");

        AtomicReference<String> prefix = new AtomicReference<>("Hello");
        Map<String, SourceBinding> sources = new LinkedHashMap<>();
        sources.put("Greeter", new SourceBinding()
                .query("greeting", args -> prefix.get() + " " + args.get("name"))
                .command("rename", args -> {
                    String next = String.valueOf(args.get("next"));
                    prefix.set("Hi " + next);
                    return "renamed:" + next;
                }));

        try (YuaiHost host = new YuaiHost(bundle, new YuaiRoute("/"), YuaiTarget.jvmServer(), sources)) {
            TreeSnapshot initial = host.getSnapshot();
            assertFalse(initial.getNodes().isEmpty());
            assertTrue(initial.getNodes().get(0).inlineText().contains("Hello JVM"));

            Long btnId = findTag(initial.getNodes(), "Button");
            assertNotNull(btnId, "Button node should exist");
            host.sendUserEvent(btnId, "click", null);

            TreeSnapshot updated = host.getSnapshot();
            assertTrue(updated.getNodes().get(0).inlineText().contains("Hi Kotlin JVM"));

            byte[] snap = host.saveSnapshot();
            assertTrue(snap.length > 0);
            byte[] secret = "jvm-host-secret".getBytes(StandardCharsets.UTF_8);
            byte[] signed = YuaiHost.signSnapshot(snap, secret);
            byte[] verified = YuaiHost.verifySnapshot(signed, secret);
            assertArrayEquals(snap, verified);

            HandoffEnvelope env = host.handoff(secret, "/assets/app.ybc", "/_yuai/bridge", "hydrate");
            assertEquals(1, env.getVersion());
            assertEquals("/assets/app.ybc", env.getBundleUrl());
            assertEquals("/_yuai/bridge", env.getBridgeUrl());
            assertEquals("hydrate", env.getMode());
            byte[] decoded = Base64.getDecoder().decode(env.getSnapshot());
            assertArrayEquals(snap, YuaiHost.verifySnapshot(decoded, secret));

            String reqJson = """
                    {
                      "requests": [
                        { "op": "subscribe", "demand_id": "d1", "source": "Greeter", "query": "greeting", "args": { "name": "World" } },
                        { "op": "command", "command_id": 7, "source": "Greeter", "command": "rename", "args": { "next": "Yuai" } },
                        { "op": "refresh", "demand_id": "d1", "source": "Greeter", "query": "greeting", "args": { "name": "World" } },
                        { "op": "unsubscribe", "demand_id": "d1" }
                      ]
                    }
                    """;
            String respJson = host.handleBridgeBatchJson(reqJson);
            assertTrue(respJson.contains("Hi Kotlin World"), "expected initial greeting in " + respJson);
            assertTrue(respJson.contains("renamed:Yuai"), "expected command result in " + respJson);
            assertTrue(respJson.contains("Hi Yuai World"), "expected refreshed greeting in " + respJson);
        }
    }
}
