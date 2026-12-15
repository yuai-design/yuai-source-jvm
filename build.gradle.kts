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
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}
