package com.agentclientprotocol.samples.intellij

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

/**
 * Registers the "ACP Chat" tool window. The panel is registered as a [com.intellij.openapi.Disposable]
 * on the tool window's content manager so the spawned agent process and coroutine scope are torn down
 * when the tool window is closed.
 */
class AcpToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = AcpChatPanel(project)
        Disposer.register(toolWindow.contentManager, panel)
        val content = ContentFactory.getInstance().createContent(panel, "Chat", false)
        toolWindow.contentManager.addContent(content)
    }
}
