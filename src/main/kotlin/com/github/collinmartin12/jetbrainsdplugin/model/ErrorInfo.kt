package com.github.collinmartin12.jetbrainsdplugin.model

data class ErrorInfo(
    val message: String,
    val filePath: String,
    val lineNumber: Int,
    val codeSnippet: String
)

data class StackOverflowResult(
    val title: String,
    val link: String,
    val score: Int,
    val isAnswered: Boolean
)
