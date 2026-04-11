package com.github.collinmartin12.jetbrainsdplugin.startup

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * Runs once when the project opens. Reserved for future startup logic.
 * Console error detection is handled by ErrorConsoleFilterProvider (registered
 * in plugin.xml) and requires no manual wiring here.
 */
class MyProjectActivity : ProjectActivity {
    override suspend fun execute(project: Project) = Unit
}
