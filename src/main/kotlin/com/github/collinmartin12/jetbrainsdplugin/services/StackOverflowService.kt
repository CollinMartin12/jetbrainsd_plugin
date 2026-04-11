package com.github.collinmartin12.jetbrainsdplugin.services

import com.github.collinmartin12.jetbrainsdplugin.model.StackOverflowResult
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

object StackOverflowService {

    private val client = HttpClient.newHttpClient()
    private val gson = Gson()

    /**
     * Searches Stack Overflow for questions matching the given query string.
     * Uses the Stack Exchange API v2.3 with relevance sorting.
     * Returns up to 5 results.
     */
    fun search(query: String): List<StackOverflowResult> {
        val trimmed = query.take(200)
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8)
        val url = "https://api.stackexchange.com/2.3/search" +
                "?order=desc&sort=relevance&intitle=$encoded&site=stackoverflow&pagesize=5"

        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept-Encoding", "gzip")
                .GET()
                .build()

            val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())

            val body = if (response.headers().firstValue("Content-Encoding").orElse("").contains("gzip")) {
                GZIPInputStream(ByteArrayInputStream(response.body())).bufferedReader().readText()
            } else {
                String(response.body(), StandardCharsets.UTF_8)
            }

            val json = gson.fromJson(body, JsonObject::class.java)
            val items = json.getAsJsonArray("items") ?: return emptyList()

            items.mapNotNull { element ->
                val obj = element.asJsonObject
                StackOverflowResult(
                    title = obj.get("title")?.asString ?: return@mapNotNull null,
                    link = obj.get("link")?.asString ?: return@mapNotNull null,
                    score = obj.get("score")?.asInt ?: 0,
                    isAnswered = obj.get("is_answered")?.asBoolean ?: false
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
