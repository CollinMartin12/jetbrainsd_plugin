package com.github.collinmartin12.jetbrainsdplugin.toolWindow

import com.github.collinmartin12.jetbrainsdplugin.model.StackOverflowResult
import com.github.collinmartin12.jetbrainsdplugin.services.MyProjectService
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.content.ContentFactory
import java.awt.BorderLayout
import java.awt.Desktop
import java.awt.Font
import java.net.URI
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*

class MyToolWindowFactory : ToolWindowFactory {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = ErrorPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, null, false)
        toolWindow.contentManager.addContent(content)
    }

    override fun shouldBeAvailable(project: Project) = true
}

/**
 * The main UI panel shown in the tool window. It is split into two sections:
 *
 *  Top    — shows the detected error message and a code snippet (±4 lines)
 *           with the offending line marked by an arrow.
 *
 *  Bottom — shows up to 5 clickable Stack Overflow results. Each result
 *           shows the question title, score, and whether it has an accepted
 *           answer. Clicking a result opens it in the system browser.
 *
 * The panel registers a change listener on [MyProjectService] so it refreshes
 * automatically whenever a new error is detected (compile or runtime).
 */
class ErrorPanel(project: Project) : JBPanel<ErrorPanel>(BorderLayout()) {

    private val projectService = project.service<MyProjectService>()

    private val statusLabel = JBLabel("<html><i>No errors detected yet. Run or compile your project to begin.</i></html>")
    private val codeArea = JBTextArea(8, 60).apply {
        isEditable = false
        font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        lineWrap = false
        background = UIManager.getColor("EditorPane.background")
    }
    private val resultsPanel = JBPanel<JBPanel<*>>().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
    }

    init {
        buildUI()
        projectService.addChangeListener { refresh() }
    }

    private fun buildUI() {
        val topPanel = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            border = BorderFactory.createTitledBorder("Detected Error")
            add(statusLabel, BorderLayout.NORTH)
            add(JBScrollPane(codeArea), BorderLayout.CENTER)
        }

        val bottomPanel = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            border = BorderFactory.createTitledBorder("Stack Overflow Results")
            add(JBScrollPane(resultsPanel), BorderLayout.CENTER)
        }

        val splitPane = JSplitPane(JSplitPane.VERTICAL_SPLIT, topPanel, bottomPanel).apply {
            resizeWeight = 0.45
        }

        add(splitPane, BorderLayout.CENTER)
    }

    private fun refresh() {
        val error = projectService.getCurrentError()
        val results = projectService.getSearchResults()

        if (error != null) {
            val location = if (error.lineNumber > 0)
                "${error.filePath} : line ${error.lineNumber}"
            else
                error.filePath

            statusLabel.text = "<html><b>${error.message}</b><br>" +
                    "<small><font color='gray'>$location</font></small></html>"
            codeArea.text = error.codeSnippet
        }

        resultsPanel.removeAll()
        if (results.isEmpty()) {
            resultsPanel.add(JBLabel("<html><i>No Stack Overflow results found.</i></html>"))
        } else {
            results.forEach { result ->
                resultsPanel.add(buildResultRow(result))
                resultsPanel.add(Box.createVerticalStrut(6))
            }
        }
        resultsPanel.revalidate()
        resultsPanel.repaint()
    }

    /**
     * Builds one row in the results list. The title is rendered as a blue
     * underlined link. A checkmark prefix indicates an answered question.
     */
    private fun buildResultRow(result: StackOverflowResult): JPanel {
        val answered = if (result.isAnswered) "[✓] " else "[ ] "
        val label = JLabel(
            "<html><a href='${result.link}'>${answered}${result.title} " +
                    "<font color='gray'>(score: ${result.score})</font></a></html>"
        ).apply {
            cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    try {
                        Desktop.getDesktop().browse(URI(result.link))
                    } catch (_: Exception) {
                    }
                }
            })
        }

        return JBPanel<JBPanel<*>>(BorderLayout()).apply {
            add(label, BorderLayout.WEST)
        }
    }
}
