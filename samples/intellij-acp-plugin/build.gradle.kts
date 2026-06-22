// Minimal IntelliJ IDEA plugin sample built on the ACP Kotlin SDK.
// It registers a "ACP Chat" Tool Window that spawns an external ACP agent
// (default: `qwen --acp`) over STDIO and streams a conversation.
plugins {
    id("org.jetbrains.intellij") version "1.17.4"
    kotlin("jvm")
}

// JDK 21 — matches the ACP SDK toolchain and IntelliJ 2024.2+ (which ships JBR 21).
kotlin {
    jvmToolchain(21)
}

// The Gradle IntelliJ Plugin injects the IDE's local repo at the project level, which makes
// Gradle ignore the repositories declared in settings.gradle.kts. Declare Maven Central here so
// the SDK's transitive deps (kotlinx-*, kotlin-logging, ...) resolve alongside the IDE artifacts.
repositories {
    mavenCentral()
}

dependencies {
    // ACP Kotlin SDK: client runtime + JSON-RPC protocol + STDIO transport.
    implementation(project(":acp"))
}

intellij {
    version.set("2024.2")
    type.set("IC") // IntelliJ IDEA Community — the sample uses only platform APIs.
    plugins.set(emptyList<String>())
}

tasks {
    patchPluginXml {
        sinceBuild.set("242")
        untilBuild.set("243.*")
    }
    runIde {
        // Configure the external agent from the command line, e.g.
        //   ./gradlew :samples:intellij-acp-plugin:runIde -Pacp.agentCommand="gemini --experimental-acp"
        val agentCmd = (project.findProperty("acp.agentCommand") as? String) ?: "qwen --acp"
        systemProperty("acp.agentCommand", agentCmd)
    }
}
