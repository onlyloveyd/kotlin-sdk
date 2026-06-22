package com.agentclientprotocol.samples

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.coroutineScope

private val logger = KotlinLogging.logger {}


/**
 * Interactive console chat app that communicates with an external ACP agent over STDIO.
 *
 * This demonstrates how to:
 * 1. Start an external agent process (e.g. `qwen --acp`, `gemini --experimental-acp`)
 * 2. Create a client transport to communicate with the process
 * 3. Support interactive console-based conversation with the agent
 * 4. Handle real-time session updates and agent responses
 *
 * The agent command defaults to `qwen --acp` and can be overridden with the
 * `ACP_AGENT_COMMAND` environment variable (space-separated tokens), e.g.
 * `ACP_AGENT_COMMAND="gemini --experimental-acp"`.
 *
 * Usage:
 * ```
 * ./gradlew :samples:kotlin-acp-client-sample:run -PmainClass=com.agentclientprotocol.samples.GeminiClientAppKt
 * ```
 */
suspend fun main() = coroutineScope {
    val agentCommand = System.getenv("ACP_AGENT_COMMAND")
        ?.split(" ")
        ?.filter { it.isNotBlank() }
        ?: listOf("qwen", "--acp")
    logger.info { "Starting ACP Client App (agent: ${agentCommand.joinToString(" ")})" }
    // Create process transport to start the external ACP agent.
    val transport = createProcessStdioTransport(this, *agentCommand.toTypedArray())
    runTerminalClient(transport)
}