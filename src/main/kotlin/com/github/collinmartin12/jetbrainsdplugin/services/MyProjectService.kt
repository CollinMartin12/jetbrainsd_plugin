package com.github.collinmartin12.jetbrainsdplugin.services

import com.github.collinmartin12.jetbrainsdplugin.model.ErrorInfo
import com.github.collinmartin12.jetbrainsdplugin.model.StackOverflowResult
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project

/**
 * Project-level service that holds the current detected error and its
 * corresponding Stack Overflow search results. The tool window listens
 * for changes via [addChangeListener] and refreshes its UI when called.
 */
@Service(Service.Level.PROJECT)
class MyProjectService(val project: Project) {

    private var currentError: ErrorInfo? = null
    private var searchResults: List<StackOverflowResult> = emptyList()
    private val listeners = mutableListOf<() -> Unit>()

    fun setError(error: ErrorInfo, results: List<StackOverflowResult>) {
        currentError = error
        searchResults = results
        listeners.forEach { it() }
    }

    fun getCurrentError(): ErrorInfo? = currentError

    fun getSearchResults(): List<StackOverflowResult> = searchResults

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }
}
