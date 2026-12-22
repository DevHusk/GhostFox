package com.example

import android.net.Uri
import org.mozilla.geckoview.GeckoSession
import java.util.UUID

enum class SearchEngine(
    val displayName: String,
    private val searchUrlTemplate: String
) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s");

    fun buildSearchUrl(query: String): String =
        searchUrlTemplate.replace("%s", Uri.encode(query))

    companion object {
        fun fromName(name: String?): SearchEngine =
            entries.firstOrNull { it.name == name } ?: DUCKDUCKGO
    }
}

enum class SecurityState {
    SECURE,
    INSECURE,
    LOCAL
}

data class BookmarkItem(
    val title: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class HistoryEntry(
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

/**
 * Represents a single open ephemeral browser tab backed by its own [GeckoSession].
 */
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val session: GeckoSession,
    var url: String = "",
    var title: String = "New Tab",
    var isLoading: Boolean = false,
    var progress: Int = 0,
    var canGoBack: Boolean = false,
    var canGoForward: Boolean = false,
    var securityState: SecurityState = SecurityState.LOCAL,
    var isDesktopMode: Boolean = false,
    var isTrackingProtectionEnabled: Boolean = false
) {
    fun displayTitle(): String =
        title.takeIf { it.isNotBlank() }
            ?: url.removePrefix("https://").removePrefix("http://").takeIf { it.isNotBlank() }
            ?: "New Tab"
}

/**
 * Parses raw omnibox input into a safe URL or search query using the active [SearchEngine].
 */
object UrlUtils {
    private val DOMAIN_REGEX = Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d+)?(/.*)?$")

    fun resolveInput(raw: String?, searchEngine: SearchEngine): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("about:", ignoreCase = true) -> trimmed
            trimmed.contains(" ") -> searchEngine.buildSearchUrl(trimmed)
            DOMAIN_REGEX.matches(trimmed) || trimmed.startsWith("localhost", ignoreCase = true) ->
                "https://$trimmed"
            else -> searchEngine.buildSearchUrl(trimmed)
        }
    }

    fun hostLabel(url: String): String {
        return try {
            Uri.parse(url).host?.removePrefix("www.") ?: url
        } catch (_: Exception) {
            url
        }
    }
}
