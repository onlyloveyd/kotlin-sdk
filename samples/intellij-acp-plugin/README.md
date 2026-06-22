# IntelliJ ACP Chat (Sample Plugin)

A minimal IntelliJ IDEA plugin that acts as an **ACP client** and chats with an external
ACP agent (default `qwen --acp`) over STDIO. It demonstrates wiring the ACP Kotlin SDK
into an IDE plugin: a Tool Window drives `initialize → session/new → session/prompt` and
renders the streamed `AgentMessageChunk` updates in a transcript.

## What it shows

- Depending on `:acp` from inside an IntelliJ plugin (JVM target).
- Spawning an external ACP agent as a child process and speaking ACP over STDIO.
- Bridging the SDK's coroutine-based streaming onto the IntelliJ EDT for UI updates.
- A `ClientSessionOperations` that auto-grants tool permissions (MVP — no dialogs).

## Requirements

- IntelliJ Platform 2024.2+ (ships JBR 21, matching the SDK's JDK 21 toolchain).
- An ACP agent on `PATH`, authenticated. Default: `qwen`. Alternatives: `claude`, `gemini`, ...

## Run in a sandbox IDE

```bash
./gradlew :samples:intellij-acp-plugin:runIde
```

This downloads a sandbox IntelliJ on first run and launches it with the plugin installed.
Open the **ACP Chat** tool window (right side), type a message, press **Enter** (or **Send**).

Use a different agent:

```bash
./gradlew :samples:intellij-acp-plugin:runIde -Pacp.agentCommand="gemini --experimental-acp"
# or via environment:
ACP_AGENT_COMMAND="claude" ./gradlew :samples:intellij-acp-plugin:runIde
```

## Build a distributable zip

```bash
./gradlew :samples:intellij-acp-plugin:buildPlugin
# artifact: samples/intellij-acp-plugin/build/distributions/*.zip
```

Install it via *Settings → Plugins → ⚙ → Install Plugin from Disk…*.

## Notes / caveats

- **Streaming display**: each `AgentMessageChunk` is appended inline within a turn, so a reply
  appears as continuous text rather than per-chunk lines.
- **Minimal capabilities**: the client advertises no `fs`/`terminal` capabilities, so the agent
  won't request file or terminal operations. Wiring those to the IntelliJ VFS / `ProcessHandler`
  is the natural next step (see the CLI sample's `TerminalClientSessionOperations`).
- **Dependency shading**: the SDK transitively brings `kotlinx.coroutines`/`serialization`/`io`,
  which the IntelliJ platform also bundles. For a production plugin you may need to shadow/relocate
  these to avoid version conflicts; this sample assumes compatible bundled versions.
