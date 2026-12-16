package design.yuai.source

/**
 * Idiomatic Kotlin DSL and extension helpers on top of the Java-compatible `yuai-source-jvm` core.
 */
fun yuaiSource(block: SourceBinding.() -> Unit): SourceBinding =
    SourceBinding().apply(block)

fun yuaiSources(block: MutableMap<String, SourceBinding>.() -> Unit): Map<String, SourceBinding> =
    linkedMapOf<String, SourceBinding>().apply(block)

fun YuaiHost.click(nodeId: Long) = sendUserEvent(nodeId, "click", null)

fun YuaiHost.input(nodeId: Long, value: String) = sendUserEvent(nodeId, "input", value)

fun YuaiHost.change(nodeId: Long, value: Any?) = sendUserEvent(nodeId, "change", value)

fun YuaiHost.submit(nodeId: Long) = sendUserEvent(nodeId, "submit", null)

fun YuaiHost.triggerShortcut(spec: String): Boolean {
    val listener = snapshot.activeListeners.firstOrNull { it.kind == "shortcut" && it.spec == spec }
        ?: return false
    sendHostEvent(listener.listenerId, null)
    return true
}

fun YuaiHost.handoffEnvelope(
    secret: ByteArray,
    bundleUrl: String,
    bridgeUrl: String,
    mode: String = "hydrate",
): HandoffEnvelope = handoff(secret, bundleUrl, bridgeUrl, mode)
