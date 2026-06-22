package com.agentclientprotocol.samples.intellij

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import javax.swing.AbstractAction
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

/**
 * The tool window UI: a read-only transcript (top), a status line, and an input row (bottom).
 *
 * Streaming ACP events are appended to the transcript on the EDT via [edt]; the heavy ACP work runs
 * off-EDT inside [AcpChatController]. Implements [Disposable] so the agent process is cleaned up when
 * the tool window content is disposed.
 */
class AcpChatPanel(project: Project) : SimpleToolWindowPanel(/* vertical = */ true, /* borderless = */ true), Disposable {

    private val transcript = JTextArea().apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
    }
    private val input = JTextField()
    private val sendBtn = JButton("Send")
    private val status = JLabel("Idle.")

    private val controller = AcpChatController(
        cwd = project.basePath ?: System.getProperty("user.dir"),
        onText = { text -> edt { transcript.append(text); transcript.caretPosition = transcript.document.length } },
        onStatus = { msg -> edt { status.text = msg } },
        onError = { msg -> edt { transcript.append(msg); transcript.caretPosition = transcript.document.length } },
    )

    init {
        val inputRow = JPanel(BorderLayout(JBUI.scale(4), JBUI.scale(4))).apply {
            add(input, BorderLayout.CENTER)
            add(sendBtn, BorderLayout.EAST)
        }
        val bottom = JPanel(BorderLayout()).apply {
            add(status, BorderLayout.NORTH)
            add(inputRow, BorderLayout.CENTER)
            border = JBUI.Borders.empty(4)
        }
        setContent(JPanel(BorderLayout()).apply {
            add(JBScrollPane(transcript), BorderLayout.CENTER)
            add(bottom, BorderLayout.SOUTH)
        })

        sendBtn.addActionListener { submit() }
        // Enter to send.
        val sendAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = submit()
        }
        input.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send")
        input.actionMap.put("send", sendAction)

        transcript.append("ACP Chat sample — talks to an external ACP agent (default: qwen --acp).\n")
        transcript.append("Override:  -Pacp.agentCommand=\"...\"   or   ACP_AGENT_COMMAND env var.\n")
        transcript.append("------------------------------------------------------------\n")
    }

    private fun submit() {
        val text = input.text.trim()
        if (text.isEmpty()) return
        if (controller.busy) {
            status.text = "Agent is responding…"
            return
        }
        input.text = ""
        sendBtn.isEnabled = false
        status.text = "Thinking…"
        controller.send(text) {
            edt {
                sendBtn.isEnabled = true
                input.requestFocusInWindow()
            }
        }
    }

    /** Run [block] on the EDT, invoking immediately if we're already there. */
    private fun edt(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block()
        else ApplicationManager.getApplication().invokeLater(block)
    }

    override fun dispose() {
        controller.dispose()
    }
}
