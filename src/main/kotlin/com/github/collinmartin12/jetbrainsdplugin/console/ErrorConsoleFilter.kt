package com.github.collinmartin12.jetbrainsdplugin.console

import com.github.collinmartin12.jetbrainsdplugin.model.ErrorInfo
import com.github.collinmartin12.jetbrainsdplugin.services.MyProjectService
import com.github.collinmartin12.jetbrainsdplugin.services.StackOverflowService
import com.intellij.execution.filters.ConsoleFilterProvider
import com.intellij.execution.filters.Filter
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem

// "Traceback (most recent call last):" marks the start of a Python stack trace
private val TRACEBACK_START = Regex("""Traceback \(most recent call last\):""")

// Matches:   File "/path/to/script.py", line 42
private val FILE_LINE_PATTERN = Regex("""^\s*File "(.+)", line (\d+)""")

// Matches exception lines like:
//   TypeError: unsupported operand type(s) for +: 'int' and 'str'
//   ValueError: invalid literal for int()
//   AttributeError: 'NoneType' object has no attribute 'split'
//   ZeroDivisionError: division by zero
private val EXCEPTION_PATTERN = Regex("""^(\w[\w.]*(?:Exception|Error|Warning))[:\s](.*)""")

/**
 * Attaches to every Run/Debug console window in PyCharm.
 *
 * It works as a simple state machine, reading the console line by line:
 *
 *  1. When it sees "Traceback (most recent call last):" it enters traceback mode.
 *  2. In traceback mode it records the LAST "File ..., line N" entry it sees —
 *     this is the innermost frame, i.e. the actual line of code that crashed.
 *  3. When it hits the final exception line (e.g. "TypeError: ...") it:
 *       - Reads that file from disk and extracts ±4 lines around the crash line
 *       - Fires a Stack Overflow search in the background
 *       - Pushes the result into [MyProjectService] so the tool window updates
 *
 *  It also catches bare exception lines that appear without a preceding traceback
 *  (e.g. from logging frameworks or Java-style single-line errors).
 *
 *  Returning null from [applyFilter] means the console text is never altered —
 *  we only observe, never modify what the user sees.
 */
class ErrorConsoleFilter(private val project: Project) : Filter {

    // State carried across successive applyFilter calls for the same console
    private var inTraceback = false
    private var lastFilePath: String? = null
    private var lastLineNumber: Int = 0

    override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
        val trimmed = line.trim()

        when {
            TRACEBACK_START.containsMatchIn(trimmed) -> {
                // Start of a new traceback — reset state
                inTraceback = true
                lastFilePath = null
                lastLineNumber = 0
            }

            inTraceback -> {
                val fileMatch = FILE_LINE_PATTERN.find(trimmed)
                if (fileMatch != null) {
                    // Keep overwriting so we always end up with the innermost frame
                    lastFilePath = fileMatch.groupValues[1]
                    lastLineNumber = fileMatch.groupValues[2].toIntOrNull() ?: 0
                } else {
                    val exMatch = EXCEPTION_PATTERN.find(trimmed)
                    if (exMatch != null) {
                        inTraceback = false
                        dispatchSearch(
                            exceptionType = exMatch.groupValues[1],
                            exceptionMessage = exMatch.groupValues[2].trim(),
                            filePath = lastFilePath,
                            lineNumber = lastLineNumber
                        )
                    }
                    // Lines like "    result = a / b" (the source echo) are ignored
                }
            }

            else -> {
                // Standalone exception without a preceding Traceback header
                val exMatch = EXCEPTION_PATTERN.find(trimmed)
                if (exMatch != null) {
                    dispatchSearch(
                        exceptionType = exMatch.groupValues[1],
                        exceptionMessage = exMatch.groupValues[2].trim(),
                        filePath = null,
                        lineNumber = 0
                    )
                }
            }
        }

        return null
    }

    /**
     * Builds an [ErrorInfo] from the parsed exception, reads the surrounding
     * source lines if a file path is available, then hands off to
     * [StackOverflowService] on a background thread.
     */
    private fun dispatchSearch(
        exceptionType: String,
        exceptionMessage: String,
        filePath: String?,
        lineNumber: Int
    ) {
        val snippet = if (filePath != null && lineNumber > 0)
            extractCodeSnippet(filePath, lineNumber)
        else
            "$exceptionType: $exceptionMessage"

        val displayPath = filePath ?: "Runtime — console output"
        val query = "$exceptionType $exceptionMessage"

        ApplicationManager.getApplication().executeOnPooledThread {
            val results = StackOverflowService.search(query)
            val errorInfo = ErrorInfo(
                message = "$exceptionType: $exceptionMessage",
                filePath = displayPath,
                lineNumber = lineNumber,
                codeSnippet = snippet
            )
            ApplicationManager.getApplication().invokeLater {
                project.service<MyProjectService>().setError(errorInfo, results)
            }
        }
    }

    /**
     * Reads [filePath] from disk and returns ±4 lines around [lineNumber].
     * The crashing line is prefixed with "→" so it stands out in the panel.
     */
    private fun extractCodeSnippet(filePath: String, lineNumber: Int): String {
        return try {
            val vFile = LocalFileSystem.getInstance().findFileByPath(filePath) ?: return ""
            val lines = String(vFile.contentsToByteArray(), Charsets.UTF_8).lines()
            val start = (lineNumber - 4).coerceAtLeast(0)
            val end = (lineNumber + 3).coerceAtMost(lines.size)
            lines.subList(start, end).mapIndexed { i, src ->
                val num = start + i + 1
                if (num == lineNumber) "→ $num: $src" else "  $num: $src"
            }.joinToString("\n")
        } catch (e: Exception) {
            ""
        }
    }
}

/**
 * Registered in plugin.xml — tells IntelliJ to attach [ErrorConsoleFilter]
 * to every Run/Debug console that opens inside this project.
 */
class ErrorConsoleFilterProvider : ConsoleFilterProvider {
    override fun getDefaultFilters(project: Project): Array<Filter> =
        arrayOf(ErrorConsoleFilter(project))
}
