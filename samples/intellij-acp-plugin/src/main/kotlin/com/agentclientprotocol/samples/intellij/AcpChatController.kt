@file:OptIn(com.agentclientprotocol.annotations.UnstableApi::class)

package com.agentclientprotocol.samples.intellij

import com.agentclientprotocol.client.Client
import com.agentclientprotocol.client.ClientInfo
import com.agentclientprotocol.client.ClientSession
import com.agentclientprotocol.common.ClientSessionOperations
import com.agentclientprotocol.common.Event
import com.agentclientprotocol.common.SessionCreationParameters
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.PermissionOption
import com.agentclientprotocol.model.RequestPermissionOutcome
import com.agentclientprotocol.model.RequestPermissionResponse
import com.agentclientprotocol.model.SessionUpdate
import com.agentclientprotocol.protocol.Protocol
import com.agentclientprotocol.transport.StdioTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.json.JsonElement

/**
 * Owns the ACP connection lifecycle for the tool window: spawns the external agent process,
 * negotiates capabilities, opens a session, and streams prompt turns back to the UI via callbacks.
 *
 * All ACP work runs on a private [CoroutineScope] backed by [Dispatchers.IO]. UI updates are pushed
 * through the [onText]/[onStatus]/[onError] callbacks, which the Swing panel bridges onto the EDT.
 *
 * @param cwd workspace root advertised to the agent via `session/new`.
 */
class AcpChatController(
    private val cwd: String,
    private val onText: (String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var process: Process? = null
    private var client: Client? = null
    private var session: ClientSession? = null

    /** Agent command to spawn. Override via `-Pacp.agentCommand` (runIde) or `ACP_AGENT_COMMAND` env. */
    private val agentCommand: List<String> =
        (System.getProperty("acp.agentCommand") ?: System.getenv("ACP_AGENT_COMMAND") ?: "qwen --acp")
            .split(" ").filter { it.isNotBlank() }

    @Volatile var busy: Boolean = false
        private set

    /** Send a user message and stream the agent's reply. [onDone] is invoked on the EDT side when the turn ends. */
    fun send(text: String, onDone: () -> Unit) {
        scope.launch {
            try {
                ensureConnected()
                onText("\nYou: $text\nAgent: ")
                busy = true
                session!!.prompt(listOf(ContentBlock.Text(text))).collect { event ->
                    when (event) {
                        is Event.SessionUpdateEvent -> renderUpdate(event.update)
                        is Event.PromptResponseEvent -> onText("\n")
                    }
                }
            } catch (e: Exception) {
                onError("\n[error] ${e.message ?: e}\n")
            } finally {
                busy = false
                onDone()
            }
        }
    }

    private fun renderUpdate(update: SessionUpdate) {
        when (update) {
            is SessionUpdate.AgentMessageChunk ->
                (update.content as? ContentBlock.Text)?.let { onText(it.text) }
            is SessionUpdate.AgentThoughtChunk ->
                (update.content as? ContentBlock.Text)?.let { onText("\n[thought] $it\n") }
            is SessionUpdate.ToolCallUpdate -> {
                val title = update.title
                if (!title.isNullOrBlank()) onText("\n[tool] $title (${update.status})\n")
            }
            else -> { /* other update kinds are intentionally ignored in this MVP */ }
        }
    }

    /** Lazily spawn the agent and open an ACP session on first use. */
    private suspend fun ensureConnected() {
        if (session != null) return
        onStatus("Starting agent: ${agentCommand.joinToString(" ")}")
        val proc = ProcessBuilder(agentCommand)
            .redirectInput(ProcessBuilder.Redirect.PIPE)
            .redirectOutput(ProcessBuilder.Redirect.PIPE)
            .redirectError(ProcessBuilder.Redirect.PIPE)
            .start()
        process = proc

        @Suppress("DEPRECATION")
        val transport = StdioTransport(
            parentScope = scope,
            ioDispatcher = Dispatchers.IO,
            input = proc.inputStream.asSource().buffered(),
            output = proc.outputStream.asSink().buffered(),
            name = "acp-agent",
        )
        val protocol = Protocol(scope, transport)
        val c = Client(protocol)
        client = c
        protocol.start()
        onStatus("Negotiating ACP capabilities…")
        c.initialize(ClientInfo()) // minimal capabilities — chat only, no fs/terminal advertised.
        session = c.newSession(SessionCreationParameters(cwd, emptyList())) { _, _ -> MinimalSessionOps() }
        onStatus("Connected to ${agentCommand.firstOrNull()}. Type a message and press Enter.")
    }

    /** Cancel the scope and tear down the spawned agent process. */
    fun dispose() {
        scope.coroutineContext[Job]?.cancel()
        process?.destroy()
        process = null
    }
}

/**
 * Minimal [ClientSessionOperations]: auto-grants the first offered permission (so tool calls can proceed
 * without a UI prompt in this MVP) and ignores out-of-band notifications.
 */
private class MinimalSessionOps : ClientSessionOperations {
    override suspend fun requestPermissions(
        toolCall: SessionUpdate.ToolCallUpdate,
        permissions: List<PermissionOption>,
        @Suppress("UNUSED_PARAMETER") _meta: JsonElement?,
    ): RequestPermissionResponse {
        val granted = permissions.firstOrNull()?.optionId
            ?: return RequestPermissionResponse(RequestPermissionOutcome.Cancelled)
        return RequestPermissionResponse(RequestPermissionOutcome.Selected(granted))
    }

    override suspend fun notify(notification: SessionUpdate, @Suppress("UNUSED_PARAMETER") _meta: JsonElement?) {
        // Non-prompt notifications (e.g. available-commands) are intentionally ignored in this MVP.
    }
}
