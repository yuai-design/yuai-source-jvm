# `yuai-source-jvm`

Pure Java & Kotlin source runtime, JNI bridge (`libyuai_jni`), and typed ContractSpec codegen (`yuai-codegen-jvm`) for [Yuai](https://github.com/yuai-design/yuai).

Zero UI toolkit or Android SDK dependencies — use the same source bindings to drive Android ([`yuai-target-compose`](https://github.com/yuai-design/yuai-target-compose)), JVM web servers (Ktor, Spring), or Compose Multiplatform desktop apps.

## Components

- **`src/main/java/design/yuai/source/`** — Zero-dependency Java 17+ core (`NativeBridge`, `YuaiHost`, `SourceBinding`, `YuaiNode`, `TreeSnapshot`, `YuaiTarget`, `YuaiRoute`, `YuaiJson`).
- **`src/main/kotlin/design/yuai/source/YuaiKotlin.kt`** — Idiomatic Kotlin DSL (`yuaiSource`, `yuaiSources`, `click`, `input`, `triggerShortcut`).
- **`jni-bridge/`** — Rust `cdylib` (`yuai_jni`) bridging `NativeBridge` to the `yuai` bytecode VM for macOS, Linux, Windows, and Android (`aarch64-linux-android`, `x86_64-linux-android`).
- **`codegen/`** — `yuai-codegen-jvm` plugin generating Kotlin `data class` / `interface` or Java 17 `record` / `interface` bindings from `yuai spec`:

```bash
yuai spec ./Main.yuai | yuai-codegen-jvm --lang kotlin --package com.example.ui > Contracts.kt
yuai spec ./Main.yuai | yuai-codegen-jvm --lang java   --package com.example.ui > YuaiContracts.java
```

## Building the JNI library

```bash
cd jni-bridge
cargo build --release
# For Android ABIs (with cargo-ndk):
# cargo ndk -t arm64-v8a -t x86_64 -o ../android/jniLibs build --release
```
