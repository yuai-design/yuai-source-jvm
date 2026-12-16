import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    `java-library`
    kotlin("jvm") version "2.0.21"
}

group = "design.yuai"
version = "0.1.0"

repositories {
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    val jniDir = file("jni-bridge/target/release").absolutePath
    val existing = System.getProperty("java.library.path")
    val libPath = if (existing.isNullOrEmpty()) jniDir else "$jniDir${File.pathSeparator}$existing"
    systemProperty("java.library.path", libPath)
}
