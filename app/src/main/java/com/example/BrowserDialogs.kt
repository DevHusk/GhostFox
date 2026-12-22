package com.example

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable dark-slate dialogs for GhostFox browser menus, tabs, bookmarks,
 * history, search engine selection, downloads, and profile/settings inspection.
 */
object BrowserDialogs {

    data class MenuCallbacks(
        val onNewTab: () -> Unit,
        val onToggleBookmark: () -> Unit,
        val onOpenBookmarks: () -> Unit,
        val onOpenHistory: () -> Unit,
        val onFindInPage: () -> Unit,
        val onShareLink: () -> Unit,
        val onCopyLink: () -> Unit,
        val onToggleDesktopMode: () -> Unit,
        val onToggleTrackingProtection: () -> Unit,
        val onToggleJavaScript: () -> Unit,
        val onPickSearchEngine: () -> Unit,
        val onOpenExternal: () -> Unit,
        val onClearStorage: () -> Unit,
        val onOpenSettings: () -> Unit,
        val onNewIdentity: () -> Unit
    )

    private fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private fun builder(activity: Activity): AlertDialog.Builder =
        AlertDialog.Builder(
            ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        )

    private fun makeRow(
        activity: Activity,
        label: String,
        subtitle: String? = null,
        accentColorRes: Int = R.color.gf_text_primary,
        trailingText: String? = null,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(activity, 50)
            setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10))
            background = ContextCompat.getDrawable(activity, R.drawable.bg_menu_row_ripple)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(activity).apply {
            text = label
            textSize = 14.5f
            setTextColor(ContextCompat.getColor(activity, accentColorRes))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(TextView(activity).apply {
                text = subtitle
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        row.addView(textCol)

        if (!trailingText.isNullOrBlank()) {
            row.addView(TextView(activity).apply {
                text = trailingText
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(activity, R.color.gf_accent_cyan))
                setPadding(dp(activity, 10), 0, 0, 0)
            })
        }
        return row
    }

    private fun divider(activity: Activity): View = View(activity).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(activity, 1)
        ).apply {
            setMargins(dp(activity, 16), dp(activity, 4), dp(activity, 16), dp(activity, 4))
        }
        setBackgroundColor(ContextCompat.getColor(activity, R.color.gf_border))
    }

    fun showMenuDialog(
        activity: Activity,
        isBookmarked: Boolean,
        isDesktopMode: Boolean,
        isTrackingProtection: Boolean,
        isJavaScriptEnabled: Boolean,
        searchEngine: SearchEngine,
        callbacks: MenuCallbacks
    ) {
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(activity, R.color.gf_surface_elevated))
            setPadding(0, dp(activity, 8), 0, dp(activity, 8))
        }

        lateinit var dialog: AlertDialog
        fun action(fn: () -> Unit): () -> Unit = {
            dialog.dismiss()
            fn()
        }

        list.addView(makeRow(activity, "New Tab", "Open fresh ephemeral tab", onClick = action(callbacks.onNewTab)))
        list.addView(
            makeRow(
                activity,
                "New ID (Wipe & Rotate)",
                "Clear all tabs, cookies, cache & rotate profile",
                accentColorRes = R.color.gf_accent_coral,
                onClick = action(callbacks.onNewIdentity)
            )
        )
        list.addView(divider(activity))
        list.addView(
            makeRow(
                activity,
                if (isBookmarked) "Remove Bookmark" else "Bookmark This Page",
                trailingText = if (isBookmarked) "SAVED" else null,
                onClick = action(callbacks.onToggleBookmark)
            )
        )
        list.addView(makeRow(activity, "Bookmarks", onClick = action(callbacks.onOpenBookmarks)))
        list.addView(makeRow(activity, "Session History", onClick = action(callbacks.onOpenHistory)))
        list.addView(makeRow(activity, "Find in Page", onClick = action(callbacks.onFindInPage)))
        list.addView(makeRow(activity, "Share Link", onClick = action(callbacks.onShareLink)))
        list.addView(makeRow(activity, "Copy Link", onClick = action(callbacks.onCopyLink)))
        list.addView(divider(activity))
        list.addView(
            makeRow(
                activity,
                "Desktop Site",
                trailingText = if (isDesktopMode) "ON" else "OFF",
                onClick = action(callbacks.onToggleDesktopMode)
            )
        )
        list.addView(
            makeRow(
                activity,
                "Tracking Protection",
                trailingText = if (isTrackingProtection) "ON" else "OFF",
                onClick = action(callbacks.onToggleTrackingProtection)
            )
        )
        list.addView(
            makeRow(
                activity,
                "JavaScript",
                trailingText = if (isJavaScriptEnabled) "ON" else "OFF",
                onClick = action(callbacks.onToggleJavaScript)
            )
        )
        list.addView(
            makeRow(
                activity,
                "Search Engine",
                subtitle = searchEngine.displayName,
                onClick = action(callbacks.onPickSearchEngine)
            )
        )
        list.addView(makeRow(activity, "Open in External App", onClick = action(callbacks.onOpenExternal)))
        list.addView(divider(activity))
        list.addView(
            makeRow(
                activity,
                "Clear Cookies & Cache",
                "Keep active profile & tabs",
                onClick = action(callbacks.onClearStorage)
            )
        )
        list.addView(
            makeRow(
                activity,
                "Profile & Settings",
                "Inspect UA, seed & homepage",
                onClick = action(callbacks.onOpenSettings)
            )
        )

        val scroll = ScrollView(activity).apply { addView(list) }
        dialog = builder(activity).setView(scroll).create()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog_surface)
        dialog.show()
    }

    fun showTabsDialog(
        activity: Activity,
        tabs: List<BrowserTab>,
        activeTabId: String?,
        onSelectTab: (BrowserTab) -> Unit,
        onCloseTab: (BrowserTab) -> Unit,
        onNewTab: () -> Unit,
        onCloseAll: () -> Unit
    ) {
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(activity, R.color.gf_surface_elevated))
            setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10))
        }

        lateinit var dialog: AlertDialog
        tabs.forEach { tab ->
            val isActive = tab.id == activeTabId
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(activity, 56)
                setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 6), dp(activity, 8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 12).toFloat()
                    setColor(
                        ContextCompat.getColor(
                            activity,
                            if (isActive) R.color.gf_bg else R.color.gf_surface
                        )
                    )
                    setStroke(
                        dp(activity, if (isActive) 2 else 1),
                        ContextCompat.getColor(
                            activity,
                            if (isActive) R.color.gf_accent_cyan else R.color.gf_border
                        )
                    )
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(activity, 8)
                }
                setOnClickListener {
                    dialog.dismiss()
                    onSelectTab(tab)
                }
            }

            val textCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(activity).apply {
                text = tab.displayTitle()
                textSize = 14f
                typeface = if (isActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            textCol.addView(TextView(activity).apply {
                text = tab.url.ifBlank { "New Tab" }
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            card.addView(textCol)

            val closeBtn = TextView(activity).apply {
                text = "✕"
                textSize = 15f
                gravity = Gravity.CENTER
                minWidth = dp(activity, 48)
                minHeight = dp(activity, 48)
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                background = ContextCompat.getDrawable(activity, R.drawable.bg_icon_ripple)
                contentDescription = "Close tab"
                setOnClickListener {
                    dialog.dismiss()
                    onCloseTab(tab)
                }
            }
            card.addView(closeBtn)
            list.addView(card)
        }

        val scroll = ScrollView(activity).apply { addView(list) }
        dialog = builder(activity)
            .setTitle("Open Tabs (${tabs.size})")
            .setView(scroll)
            .setPositiveButton("+ New Tab") { _, _ -> onNewTab() }
            .setNeutralButton("Close All") { _, _ -> onCloseAll() }
            .setNegativeButton("Done", null)
            .create()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog_surface)
        dialog.show()
    }

    fun showBookmarksDialog(
        activity: Activity,
        bookmarks: List<BookmarkItem>,
        onOpen: (BookmarkItem) -> Unit,
        onRemove: (BookmarkItem) -> Unit,
        onAddCurrent: () -> Unit
    ) {
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(activity, R.color.gf_surface_elevated))
            setPadding(0, dp(activity, 6), 0, dp(activity, 6))
        }

        lateinit var dialog: AlertDialog
        if (bookmarks.isEmpty()) {
            list.addView(TextView(activity).apply {
                text = "No bookmarks saved yet."
                textSize = 13.5f
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 18))
            })
        } else {
            bookmarks.forEach { item ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(activity, 54)
                    setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 4), dp(activity, 8))
                    background = ContextCompat.getDrawable(activity, R.drawable.bg_menu_row_ripple)
                    setOnClickListener {
                        dialog.dismiss()
                        onOpen(item)
                    }
                }
                val textCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(activity).apply {
                    text = item.title
                    textSize = 14f
                    setTextColor(ContextCompat.getColor(activity, R.color.gf_text_primary))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                textCol.addView(TextView(activity).apply {
                    text = item.url
                    textSize = 11.5f
                    setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(textCol)
                row.addView(TextView(activity).apply {
                    text = "✕"
                    textSize = 14f
                    gravity = Gravity.CENTER
                    minWidth = dp(activity, 48)
                    minHeight = dp(activity, 48)
                    setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                    background = ContextCompat.getDrawable(activity, R.drawable.bg_icon_ripple)
                    contentDescription = "Delete bookmark"
                    setOnClickListener {
                        dialog.dismiss()
                        onRemove(item)
                    }
                })
                list.addView(row)
            }
        }

        val scroll = ScrollView(activity).apply { addView(list) }
        dialog = builder(activity)
            .setTitle("Bookmarks")
            .setView(scroll)
            .setPositiveButton("+ Add Current") { _, _ -> onAddCurrent() }
            .setNegativeButton("Close", null)
            .create()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog_surface)
        dialog.show()
    }

    fun showHistoryDialog(
        activity: Activity,
        history: List<HistoryEntry>,
        onOpen: (HistoryEntry) -> Unit,
        onClear: () -> Unit
    ) {
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(activity, R.color.gf_surface_elevated))
            setPadding(0, dp(activity, 6), 0, dp(activity, 6))
        }

        lateinit var dialog: AlertDialog
        if (history.isEmpty()) {
            list.addView(TextView(activity).apply {
                text = "No pages visited in this ephemeral session."
                textSize = 13.5f
                setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
                setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 18))
            })
        } else {
            val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
            history.forEach { entry ->
                list.addView(
                    makeRow(
                        activity,
                        label = entry.title.ifBlank { UrlUtils.hostLabel(entry.url) },
                        subtitle = entry.url,
                        trailingText = formatter.format(Date(entry.visitedAt)),
                        onClick = {
                            dialog.dismiss()
                            onOpen(entry)
                        }
                    )
                )
            }
        }

        val scroll = ScrollView(activity).apply { addView(list) }
        dialog = builder(activity)
            .setTitle("Session History")
            .setView(scroll)
            .setNeutralButton("Clear") { _, _ -> onClear() }
            .setNegativeButton("Close", null)
            .create()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog_surface)
        dialog.show()
    }

    fun showSearchEngineDialog(
        activity: Activity,
        current: SearchEngine,
        onSelect: (SearchEngine) -> Unit
    ) {
        val engines = SearchEngine.entries
        val labels = engines.map { it.displayName }.toTypedArray()
        val checkedIdx = engines.indexOf(current)
        builder(activity)
            .setTitle("Default Search Engine")
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                onSelect(engines[which])
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showProfileAndSettingsDialog(
        activity: Activity,
        profile: DeviceProfile?,
        homepageUrl: String,
        securityState: SecurityState,
        onSaveHomepage: (String) -> Unit,
        onClearBookmarks: () -> Unit,
        onRotateIdentity: () -> Unit
    ) {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(activity, 18)
            setPadding(pad, dp(activity, 12), pad, dp(activity, 8))
        }

        val securityLabel = when (securityState) {
            SecurityState.SECURE -> "HTTPS (Encrypted connection)"
            SecurityState.INSECURE -> "HTTP (Unencrypted — be careful)"
            SecurityState.LOCAL -> "Local / Internal page"
        }

        val infoText = buildString {
            appendLine("Connection: $securityLabel")
            if (profile != null) {
                appendLine("Profile: ${profile.name}")
                appendLine("Canvas Noise Seed: #${profile.canvasNoiseSeed}")
                appendLine("CPU Cores: ${profile.hardwareConcurrency}")
                appendLine()
                append("User-Agent:\n${profile.userAgent}")
            }
        }

        container.addView(TextView(activity).apply {
            text = infoText
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setTextColor(ContextCompat.getColor(activity, R.color.gf_text_secondary))
        })

        container.addView(TextView(activity).apply {
            text = "Homepage URL"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(activity, R.color.gf_text_primary))
            setPadding(0, dp(activity, 16), 0, dp(activity, 6))
        })

        val homepageInput = EditText(activity).apply {
            setText(homepageUrl)
            textSize = 13f
            setTextColor(ContextCompat.getColor(activity, R.color.gf_text_primary))
            setBackgroundResource(R.drawable.bg_url_input)
            setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10))
            minHeight = dp(activity, 48)
            isSingleLine = true
        }
        container.addView(homepageInput)

        builder(activity)
            .setTitle("Identity & Settings")
            .setView(ScrollView(activity).apply { addView(container) })
            .setPositiveButton("Save") { _, _ ->
                onSaveHomepage(homepageInput.text?.toString().orEmpty().trim())
            }
            .setNeutralButton("Rotate ID") { _, _ -> onRotateIdentity() }
            .setNegativeButton("Clear Bookmarks") { _, _ -> onClearBookmarks() }
            .show()
    }

    fun showDownloadDialog(
        activity: Activity,
        fileName: String,
        mimeType: String?,
        url: String,
        onConfirm: () -> Unit
    ) {
        builder(activity)
            .setTitle("Download file?")
            .setMessage("$fileName\n${mimeType ?: "application/octet-stream"}\n\nFrom: ${UrlUtils.hostLabel(url)}")
            .setPositiveButton("Download") { _, _ -> onConfirm() }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
