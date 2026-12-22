package com.example

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores lightweight user browser preferences and bookmarks locally on-device.
 * Session data (tabs, history, cookies, cache, DOM storage) is NEVER saved here
 * and is always wiped on launch and New ID.
 */
class BrowserStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var searchEngine: SearchEngine
        get() = SearchEngine.fromName(prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.DUCKDUCKGO.name))
        set(value) = prefs.edit().putString(KEY_SEARCH_ENGINE, value.name).apply()

    var homepageUrl: String
        get() = prefs.getString(KEY_HOMEPAGE, DEFAULT_HOMEPAGE) ?: DEFAULT_HOMEPAGE
        set(value) = prefs.edit().putString(KEY_HOMEPAGE, value.ifBlank { DEFAULT_HOMEPAGE }).apply()

    var trackingProtectionEnabled: Boolean
        get() = prefs.getBoolean(KEY_TRACKING_PROTECTION, false)
        set(value) = prefs.edit().putBoolean(KEY_TRACKING_PROTECTION, value).apply()

    var javascriptEnabled: Boolean
        get() = prefs.getBoolean(KEY_JS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_JS_ENABLED, value).apply()

    var desktopModeDefault: Boolean
        get() = prefs.getBoolean(KEY_DESKTOP_DEFAULT, false)
        set(value) = prefs.edit().putBoolean(KEY_DESKTOP_DEFAULT, value).apply()

    fun getBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString(KEY_BOOKMARKS, null)
        if (raw.isNullOrBlank()) return defaultBookmarks()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val title = obj.optString("title")
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(BookmarkItem(title = title.ifBlank { url }, url = url, addedAt = obj.optLong("addedAt")))
                    }
                }
            }
        } catch (_: Exception) {
            defaultBookmarks()
        }
    }

    fun isBookmarked(url: String): Boolean =
        url.isNotBlank() && getBookmarks().any { it.url == url }

    /**
     * Toggles [url] in bookmarks. Returns true if added, false if removed.
     */
    fun toggleBookmark(title: String, url: String): Boolean {
        val current = getBookmarks().toMutableList()
        val existingIdx = current.indexOfFirst { it.url == url }
        return if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            saveBookmarks(current)
            false
        } else {
            current.add(0, BookmarkItem(title = title.ifBlank { UrlUtils.hostLabel(url) }, url = url))
            saveBookmarks(current)
            true
        }
    }

    fun removeBookmark(url: String) {
        val filtered = getBookmarks().filterNot { it.url == url }
        saveBookmarks(filtered)
    }

    fun clearBookmarks() {
        prefs.edit().putString(KEY_BOOKMARKS, "[]").apply()
    }

    private fun saveBookmarks(list: List<BookmarkItem>) {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("url", item.url)
                    put("addedAt", item.addedAt)
                }
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, array.toString()).apply()
    }

    private fun defaultBookmarks(): List<BookmarkItem> = listOf(
        BookmarkItem("BrowserLeaks JS", "https://browserleaks.com/javascript"),
        BookmarkItem("DuckDuckGo", "https://duckduckgo.com"),
        BookmarkItem("Wikipedia", "https://www.wikipedia.org"),
        BookmarkItem("GitHub", "https://github.com"),
        BookmarkItem("Hacker News", "https://news.ycombinator.com")
    )

    companion object {
        private const val PREFS_NAME = "ghostfox_prefs"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_HOMEPAGE = "homepage_url"
        private const val KEY_TRACKING_PROTECTION = "tracking_protection_v2"
        private const val KEY_JS_ENABLED = "javascript_enabled"
        private const val KEY_DESKTOP_DEFAULT = "desktop_mode_default"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        const val DEFAULT_HOMEPAGE = "https://browserleaks.com/javascript"
    }
}
