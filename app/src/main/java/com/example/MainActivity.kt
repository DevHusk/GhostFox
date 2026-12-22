package com.example

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.URLUtil
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebResponse
import java.io.File

/**
 * GhostFox: Ephemeral Mozilla GeckoView browser combining full everyday browser
 * features (multi-tab, smart omnibox search, bookmarks, session history, find-in-page,
 * downloads, desktop mode, JS/tracking toggles, native prompts, fullscreen video)
 * with auto-wiped storage, Firefox-Android profile rotation, and built-in canvas noise.
 */
class MainActivity : ComponentActivity() {

    private lateinit var rootContainer: View
    private lateinit var toolbarContainer: View
    private lateinit var bottomNavBar: View
    private lateinit var securityButton: ImageButton
    private lateinit var urlInput: EditText
    private lateinit var reloadButton: ImageButton
    private lateinit var newIdButton: Button
    private lateinit var statusDot: View
    private lateinit var profileBadge: TextView
    private lateinit var sessionStatus: TextView
    private lateinit var pageProgress: ProgressBar

    private lateinit var findBar: View
    private lateinit var findInput: EditText
    private lateinit var findCount: TextView
    private lateinit var findPrevButton: ImageButton
    private lateinit var findNextButton: ImageButton
    private lateinit var findCloseButton: ImageButton

    private lateinit var geckoView: GeckoView
    private lateinit var backButton: ImageButton
    private lateinit var forwardButton: ImageButton
    private lateinit var homeButton: ImageButton
    private lateinit var tabsButton: FrameLayout
    private lateinit var tabCountText: TextView
    private lateinit var menuButton: ImageButton

    private lateinit var store: BrowserStore
    private lateinit var promptHandler: GeckoPromptHandler
    private lateinit var runtime: GeckoRuntime

    private var shieldExtension: WebExtension? = null
    private var backgroundPort: WebExtension.Port? = null
    private var activeProfile: DeviceProfile? = null

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTab: BrowserTab? = null
    private val sessionHistory = mutableListOf<HistoryEntry>()

    private var isTransitioningIdentity = false
    private var isFullscreen = false
    private var findQuery = ""
    private lateinit var backPressedCallback: OnBackPressedCallback

    private val backgroundMessageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            backgroundPort = port
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    activeProfile?.let { pushProfileToBackground(it) }
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    if (backgroundPort === port) backgroundPort = null
                }
            })
            activeProfile?.let { pushProfileToBackground(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        store = BrowserStore(this)
        promptHandler = GeckoPromptHandler(this)

        bindViews()
        applyEdgeToEdgeInsets()
        setupBackNavigation()
        setupControls()

        runtime = getOrCreateRuntime(
            applicationContext,
            store.javascriptEnabled,
            store.trackingProtectionEnabled
        )
        installShieldExtensionAndStart()
    }

    private fun bindViews() {
        rootContainer = findViewById(R.id.root_container)
        toolbarContainer = findViewById(R.id.toolbar_container)
        bottomNavBar = findViewById(R.id.bottom_nav_bar)
        securityButton = findViewById(R.id.btn_security)
        urlInput = findViewById(R.id.url_input)
        reloadButton = findViewById(R.id.btn_reload)
        newIdButton = findViewById(R.id.btn_new_id)
        statusDot = findViewById(R.id.status_dot)
        profileBadge = findViewById(R.id.profile_badge)
        sessionStatus = findViewById(R.id.session_status)
        pageProgress = findViewById(R.id.page_progress)

        findBar = findViewById(R.id.find_bar)
        findInput = findViewById(R.id.find_input)
        findCount = findViewById(R.id.find_count)
        findPrevButton = findViewById(R.id.btn_find_prev)
        findNextButton = findViewById(R.id.btn_find_next)
        findCloseButton = findViewById(R.id.btn_find_close)

        geckoView = findViewById(R.id.geckoview)
        backButton = findViewById(R.id.btn_back)
        forwardButton = findViewById(R.id.btn_forward)
        homeButton = findViewById(R.id.btn_home)
        tabsButton = findViewById(R.id.btn_tabs)
        tabCountText = findViewById(R.id.tab_count_text)
        menuButton = findViewById(R.id.btn_menu)
    }

    private fun applyEdgeToEdgeInsets() {
        val baseTop = toolbarContainer.paddingTop
        val baseBottom = bottomNavBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())

            toolbarContainer.updatePadding(top = if (isFullscreen) 0 else sysBars.top + baseTop)
            bottomNavBar.visibility = if (isFullscreen || imeVisible) View.GONE else View.VISIBLE
            bottomNavBar.updatePadding(bottom = sysBars.bottom + baseBottom)
            view.updatePadding(bottom = if (imeVisible) ime.bottom else 0)
            insets
        }
    }

    private fun setupBackNavigation() {
        backPressedCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                when {
                    isFullscreen -> activeTab?.session?.exitFullScreen()
                    findBar.visibility == View.VISIBLE -> closeFindBar()
                    activeTab?.canGoBack == true -> activeTab?.session?.goBack()
                }
                syncBackCallback()
            }
        }
        onBackPressedDispatcher.addCallback(this, backPressedCallback)
    }

    private fun syncBackCallback() {
        backPressedCallback.isEnabled =
            isFullscreen || findBar.visibility == View.VISIBLE || activeTab?.canGoBack == true
    }

    private fun setupControls() {
        securityButton.setOnClickListener { openProfileAndSettings() }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submitOmniboxInput()
                true
            } else {
                false
            }
        }

        reloadButton.setOnClickListener {
            val tab = activeTab ?: return@setOnClickListener
            if (tab.isLoading) tab.session.stop() else tab.session.reload()
        }

        newIdButton.setOnClickListener {
            if (!isTransitioningIdentity) {
                val targetUrl = activeTab?.url?.takeIf { it.isNotBlank() } ?: store.homepageUrl
                hideKeyboard(urlInput)
                resetEphemeralIdentity(targetUrl)
            }
        }

        backButton.setOnClickListener {
            activeTab?.takeIf { it.canGoBack }?.session?.goBack()
        }

        forwardButton.setOnClickListener {
            activeTab?.takeIf { it.canGoForward }?.session?.goForward()
        }

        homeButton.setOnClickListener {
            navigateActiveTab(store.homepageUrl)
        }

        tabsButton.setOnClickListener { openTabsSwitcher() }
        menuButton.setOnClickListener { openBrowserMenu() }

        findInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                runFind(findInput.text?.toString().orEmpty(), backwards = false)
                true
            } else {
                false
            }
        }
        findPrevButton.setOnClickListener {
            runFind(findInput.text?.toString().orEmpty(), backwards = true)
        }
        findNextButton.setOnClickListener {
            runFind(findInput.text?.toString().orEmpty(), backwards = false)
        }
        findCloseButton.setOnClickListener { closeFindBar() }
    }

    private fun installShieldExtensionAndStart() {
        val startUrl = store.homepageUrl
        setWipingUiState(true)

        runtime.webExtensionController
            .installBuiltIn(EXTENSION_URI)
            .accept(
                { extension ->
                    shieldExtension = extension
                    extension?.setMessageDelegate(backgroundMessageDelegate, NATIVE_APP_ID)
                    resetEphemeralIdentity(startUrl)
                },
                { throwable ->
                    Log.e(TAG, "Failed to install built-in extension", throwable)
                    runOnUiThread {
                        Toast.makeText(this, R.string.extension_error, Toast.LENGTH_SHORT).show()
                        resetEphemeralIdentity(startUrl)
                    }
                }
            )
    }

    /**
     * Full ephemeral wipe & profile rotation: closes all tabs, clears session history,
     * wipes GeckoView storage (cookies, site data, cache, DOM storage), generates a fresh
     * Firefox-Android DeviceProfile + canvas noise seed, and opens one clean tab.
     */
    private fun resetEphemeralIdentity(targetUrl: String) {
        isTransitioningIdentity = true
        closeFindBar()
        setWipingUiState(true)

        val newProfile = DeviceProfile.generate(excludeName = activeProfile?.name)
        activeProfile = newProfile

        geckoView.releaseSession()
        tabs.forEach { it.session.close() }
        tabs.clear()
        sessionHistory.clear()
        activeTab = null
        updateTabCountBadge()

        runtime.storageController
            .clearData(StorageController.ClearFlags.ALL)
            .accept(
                {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) completeIdentityReset(newProfile, targetUrl)
                    }
                },
                { throwable ->
                    Log.w(TAG, "clearData reported warning; continuing fresh session", throwable)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) completeIdentityReset(newProfile, targetUrl)
                    }
                }
            )
    }

    private fun completeIdentityReset(profile: DeviceProfile, targetUrl: String) {
        pushProfileToBackground(profile)
        isTransitioningIdentity = false
        setWipingUiState(false)

        val tab = createTab(profile = profile, initialUrl = targetUrl, loadImmediately = true)
        selectTab(tab)

        Toast.makeText(
            this,
            getString(R.string.profile_toast_format, profile.name, profile.canvasNoiseSeed),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun createTab(
        profile: DeviceProfile,
        initialUrl: String,
        loadImmediately: Boolean
    ): BrowserTab {
        val desktopMode = store.desktopModeDefault
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(store.trackingProtectionEnabled)
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .userAgentOverride(if (desktopMode) DESKTOP_FIREFOX_UA else profile.userAgent)
            .build()

        val session = GeckoSession(sessionSettings)
        val tab = BrowserTab(
            session = session,
            url = initialUrl,
            isDesktopMode = desktopMode,
            isTrackingProtectionEnabled = store.trackingProtectionEnabled
        )

        attachSessionDelegates(tab)
        session.open(runtime)
        tabs.add(tab)
        updateTabCountBadge()

        if (loadImmediately && initialUrl.isNotBlank()) {
            session.loadUri(initialUrl)
        }
        return tab
    }

    private fun attachSessionDelegates(tab: BrowserTab) {
        val session = tab.session
        session.promptDelegate = promptHandler
        session.permissionDelegate = promptHandler

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canGoBack = canGoBack
                runOnUiThread { if (tab === activeTab) syncNavigationUi(tab) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canGoForward = canGoForward
                runOnUiThread { if (tab === activeTab) syncNavigationUi(tab) }
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    tab.url = url
                    runOnUiThread {
                        if (tab === activeTab && !urlInput.hasFocus()) {
                            urlInput.setText(url)
                        }
                    }
                }
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                val profile = activeProfile ?: return null
                val newTab = createTab(profile = profile, initialUrl = uri, loadImmediately = false)
                runOnUiThread { selectTab(newTab) }
                return GeckoResult.fromValue(newTab.session)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                val isWebScheme = uri.startsWith("https://", true) ||
                    uri.startsWith("http://", true) ||
                    uri.startsWith("about:", true) ||
                    uri.startsWith("data:", true) ||
                    uri.startsWith("blob:", true)
                if (!isWebScheme) {
                    openExternalUri(uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.url = url
                tab.isLoading = true
                tab.progress = 10
                runOnUiThread { if (tab === activeTab) syncLoadingUi(tab) }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
                tab.isLoading = progress in 1..99
                runOnUiThread { if (tab === activeTab) syncLoadingUi(tab) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.isLoading = false
                tab.progress = if (success) 100 else 0
                if (success && tab.url.startsWith("http")) {
                    recordHistory(tab.displayTitle(), tab.url)
                }
                runOnUiThread {
                    if (tab === activeTab) {
                        syncLoadingUi(tab)
                        syncStatusStrip(tab, failed = !success)
                    }
                }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                tab.securityState = when {
                    securityInfo.isSecure -> SecurityState.SECURE
                    tab.url.startsWith("about:") -> SecurityState.LOCAL
                    else -> SecurityState.INSECURE
                }
                runOnUiThread { if (tab === activeTab) syncSecurityIcon(tab.securityState) }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    tab.title = title
                    updateHistoryTitle(tab.url, title)
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                runOnUiThread { applyFullscreen(fullScreen) }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val fileName = URLUtil.guessFileName(response.uri, null, response.headers["content-type"])
                val mime = response.headers["content-type"]
                runOnUiThread {
                    BrowserDialogs.showDownloadDialog(
                        this@MainActivity,
                        fileName = fileName,
                        mimeType = mime,
                        url = response.uri
                    ) {
                        enqueueDownload(response.uri, fileName, mime)
                    }
                }
            }

            override fun onCrash(session: GeckoSession) {
                Log.w(TAG, "Tab content process crashed; restarting ephemeral session")
                runOnUiThread {
                    if (tab === activeTab && !isFinishing && !isDestroyed) {
                        resetEphemeralIdentity(tab.url.ifBlank { store.homepageUrl })
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                Log.w(TAG, "Tab content process killed; restarting ephemeral session")
                runOnUiThread {
                    if (tab === activeTab && !isFinishing && !isDestroyed) {
                        resetEphemeralIdentity(tab.url.ifBlank { store.homepageUrl })
                    }
                }
            }
        }

        shieldExtension?.let { ext ->
            val profile = activeProfile ?: return@let
            val delegate = object : WebExtension.MessageDelegate {
                override fun onMessage(
                    nativeApp: String,
                    message: Any,
                    sender: WebExtension.MessageSender
                ): GeckoResult<Any>? =
                    if (nativeApp == NATIVE_APP_ID) GeckoResult.fromValue(profile.toJsonObject()) else null
            }
            session.webExtensionController.setMessageDelegate(ext, delegate, NATIVE_APP_ID)
        }
    }

    private fun selectTab(tab: BrowserTab) {
        if (activeTab === tab && geckoView.session === tab.session) return
        closeFindBar()
        geckoView.releaseSession()
        activeTab = tab
        geckoView.setSession(tab.session)

        urlInput.setText(tab.url)
        syncNavigationUi(tab)
        syncLoadingUi(tab)
        syncSecurityIcon(tab.securityState)
        syncStatusStrip(tab, failed = false)
        updateTabCountBadge()
    }

    private fun closeTab(tab: BrowserTab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return

        val wasActive = tab === activeTab
        if (wasActive) {
            geckoView.releaseSession()
            activeTab = null
        }
        tab.session.close()
        tabs.removeAt(index)

        if (tabs.isEmpty()) {
            val profile = activeProfile ?: DeviceProfile.generate()
            activeProfile = profile
            selectTab(createTab(profile, store.homepageUrl, loadImmediately = true))
        } else if (wasActive) {
            selectTab(tabs[index.coerceAtMost(tabs.lastIndex)])
        } else {
            updateTabCountBadge()
        }
    }

    private fun navigateActiveTab(url: String) {
        val tab = activeTab
        if (tab == null) {
            val profile = activeProfile ?: DeviceProfile.generate()
            activeProfile = profile
            selectTab(createTab(profile, url, loadImmediately = true))
        } else {
            tab.url = url
            urlInput.setText(url)
            tab.session.loadUri(url)
        }
    }

    private fun submitOmniboxInput() {
        val resolved = UrlUtils.resolveInput(urlInput.text?.toString(), store.searchEngine)
        if (resolved == null) {
            Toast.makeText(this, R.string.url_error, Toast.LENGTH_SHORT).show()
            return
        }
        hideKeyboard(urlInput)
        urlInput.clearFocus()
        navigateActiveTab(resolved)
    }

    private fun openTabsSwitcher() {
        BrowserDialogs.showTabsDialog(
            activity = this,
            tabs = tabs.toList(),
            activeTabId = activeTab?.id,
            onSelectTab = { selectTab(it) },
            onCloseTab = { closeTab(it) },
            onNewTab = {
                val profile = activeProfile ?: DeviceProfile.generate()
                activeProfile = profile
                selectTab(createTab(profile, store.homepageUrl, loadImmediately = true))
            },
            onCloseAll = {
                resetEphemeralIdentity(store.homepageUrl)
            }
        )
    }

    private fun openBrowserMenu() {
        val tab = activeTab
        val currentUrl = tab?.url.orEmpty()
        val isBookmarked = store.isBookmarked(currentUrl)
        val isDesktop = tab?.isDesktopMode ?: store.desktopModeDefault
        val isTracking = tab?.isTrackingProtectionEnabled ?: store.trackingProtectionEnabled

        BrowserDialogs.showMenuDialog(
            activity = this,
            isBookmarked = isBookmarked,
            isDesktopMode = isDesktop,
            isTrackingProtection = isTracking,
            isJavaScriptEnabled = store.javascriptEnabled,
            searchEngine = store.searchEngine,
            callbacks = BrowserDialogs.MenuCallbacks(
                onNewTab = {
                    val profile = activeProfile ?: DeviceProfile.generate()
                    activeProfile = profile
                    selectTab(createTab(profile, store.homepageUrl, loadImmediately = true))
                },
                onToggleBookmark = {
                    if (currentUrl.startsWith("http")) {
                        val added = store.toggleBookmark(tab?.displayTitle().orEmpty(), currentUrl)
                        Toast.makeText(
                            this,
                            if (added) R.string.bookmark_added else R.string.bookmark_removed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onOpenBookmarks = { openBookmarksDialog() },
                onOpenHistory = { openHistoryDialog() },
                onFindInPage = { openFindBar() },
                onShareLink = { shareUrl(currentUrl, tab?.displayTitle().orEmpty()) },
                onCopyLink = { copyUrl(currentUrl) },
                onToggleDesktopMode = { toggleDesktopMode() },
                onToggleTrackingProtection = { toggleTrackingProtection() },
                onToggleJavaScript = { toggleJavaScript() },
                onPickSearchEngine = {
                    BrowserDialogs.showSearchEngineDialog(this, store.searchEngine) { chosen ->
                        store.searchEngine = chosen
                        Toast.makeText(this, "Search: ${chosen.displayName}", Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenExternal = { openExternalUri(currentUrl) },
                onClearStorage = {
                    runtime.storageController.clearData(StorageController.ClearFlags.ALL).accept {
                        runOnUiThread {
                            Toast.makeText(this, R.string.cookies_cleared, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenSettings = { openProfileAndSettings() },
                onNewIdentity = {
                    resetEphemeralIdentity(currentUrl.ifBlank { store.homepageUrl })
                }
            )
        )
    }

    private fun openBookmarksDialog() {
        BrowserDialogs.showBookmarksDialog(
            activity = this,
            bookmarks = store.getBookmarks(),
            onOpen = { navigateActiveTab(it.url) },
            onRemove = {
                store.removeBookmark(it.url)
                Toast.makeText(this, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
            },
            onAddCurrent = {
                val tab = activeTab ?: return@showBookmarksDialog
                if (tab.url.startsWith("http") && !store.isBookmarked(tab.url)) {
                    store.toggleBookmark(tab.displayTitle(), tab.url)
                    Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun openHistoryDialog() {
        BrowserDialogs.showHistoryDialog(
            activity = this,
            history = sessionHistory.toList(),
            onOpen = { navigateActiveTab(it.url) },
            onClear = {
                sessionHistory.clear()
                Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun openProfileAndSettings() {
        BrowserDialogs.showProfileAndSettingsDialog(
            activity = this,
            profile = activeProfile,
            homepageUrl = store.homepageUrl,
            securityState = activeTab?.securityState ?: SecurityState.LOCAL,
            onSaveHomepage = { raw ->
                val resolved = UrlUtils.resolveInput(raw, store.searchEngine) ?: BrowserStore.DEFAULT_HOMEPAGE
                store.homepageUrl = resolved
                Toast.makeText(this, "Homepage updated", Toast.LENGTH_SHORT).show()
            },
            onClearBookmarks = {
                store.clearBookmarks()
                Toast.makeText(this, "Bookmarks cleared", Toast.LENGTH_SHORT).show()
            },
            onRotateIdentity = {
                resetEphemeralIdentity(activeTab?.url?.ifBlank { store.homepageUrl } ?: store.homepageUrl)
            }
        )
    }

    private fun toggleDesktopMode() {
        val tab = activeTab ?: return
        val profile = activeProfile ?: return
        val enableDesktop = !tab.isDesktopMode
        tab.isDesktopMode = enableDesktop
        store.desktopModeDefault = enableDesktop

        tab.session.settings.userAgentMode = if (enableDesktop) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        tab.session.settings.userAgentOverride = if (enableDesktop) DESKTOP_FIREFOX_UA else profile.userAgent
        syncStatusStrip(tab, failed = false)
        tab.session.reload()
    }

    private fun toggleTrackingProtection() {
        val tab = activeTab ?: return
        val enabled = !tab.isTrackingProtectionEnabled
        tab.isTrackingProtectionEnabled = enabled
        store.trackingProtectionEnabled = enabled
        applyContentBlockingPolicy(runtime.settings.contentBlocking, enabled)
        tab.session.settings.useTrackingProtection = enabled
        syncStatusStrip(tab, failed = false)
        tab.session.reload()
    }

    private fun toggleJavaScript() {
        val enabled = !store.javascriptEnabled
        store.javascriptEnabled = enabled
        runtime.settings.javaScriptEnabled = enabled
        activeTab?.let {
            syncStatusStrip(it, failed = false)
            it.session.reload()
        }
    }

    private fun openFindBar() {
        findBar.visibility = View.VISIBLE
        findInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT)
        syncBackCallback()
    }

    private fun closeFindBar() {
        if (findBar.visibility != View.VISIBLE) return
        findBar.visibility = View.GONE
        findQuery = ""
        findCount.setText(R.string.find_no_matches)
        activeTab?.session?.finder?.clear()
        hideKeyboard(findInput)
        syncBackCallback()
    }

    private fun runFind(query: String, backwards: Boolean) {
        val session = activeTab?.session ?: return
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            session.finder.clear()
            findCount.setText(R.string.find_no_matches)
            return
        }
        val flags = if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else 0
        val searchArg = if (trimmed == findQuery) null else trimmed
        findQuery = trimmed
        session.finder.find(searchArg, flags).accept(
            { result ->
                runOnUiThread {
                    if (result != null && result.total > 0) {
                        findCount.text = "${result.current}/${result.total}"
                    } else {
                        findCount.setText(R.string.find_no_matches)
                    }
                }
            },
            { _ ->
                runOnUiThread { findCount.setText(R.string.find_no_matches) }
            }
        )
    }

    private fun shareUrl(url: String, title: String) {
        if (url.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(intent, "Share link"))
    }

    private fun copyUrl(url: String) {
        if (url.isBlank()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("URL", url))
        Toast.makeText(this, R.string.copied_link, Toast.LENGTH_SHORT).show()
    }

    private fun openExternalUri(uriString: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.no_external_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun enqueueDownload(url: String, fileName: String, mimeType: String?) {
        try {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Download enqueue failed", e)
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyFullscreen(enterFullscreen: Boolean) {
        isFullscreen = enterFullscreen
        val controller = WindowCompat.getInsetsController(window, rootContainer)
        if (enterFullscreen) {
            toolbarContainer.visibility = View.GONE
            bottomNavBar.visibility = View.GONE
            pageProgress.visibility = View.INVISIBLE
            findBar.visibility = View.GONE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            toolbarContainer.visibility = View.VISIBLE
            bottomNavBar.visibility = View.VISIBLE
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        ViewCompat.requestApplyInsets(rootContainer)
        syncBackCallback()
    }

    private fun recordHistory(title: String, url: String) {
        if (sessionHistory.firstOrNull()?.url == url) return
        sessionHistory.add(0, HistoryEntry(title = title, url = url))
        if (sessionHistory.size > 100) sessionHistory.removeAt(sessionHistory.lastIndex)
    }

    private fun updateHistoryTitle(url: String, title: String) {
        val idx = sessionHistory.indexOfFirst { it.url == url }
        if (idx >= 0) {
            sessionHistory[idx] = sessionHistory[idx].copy(title = title)
        }
    }

    private fun syncNavigationUi(tab: BrowserTab) {
        backButton.isEnabled = tab.canGoBack
        backButton.alpha = if (tab.canGoBack) 1f else 0.38f
        forwardButton.isEnabled = tab.canGoForward
        forwardButton.alpha = if (tab.canGoForward) 1f else 0.38f
        syncBackCallback()
    }

    private fun syncLoadingUi(tab: BrowserTab) {
        if (tab.isLoading) {
            pageProgress.visibility = View.VISIBLE
            pageProgress.progress = tab.progress.coerceIn(5, 99)
            reloadButton.setImageResource(R.drawable.ic_close)
            reloadButton.contentDescription = getString(R.string.action_stop_desc)
        } else {
            pageProgress.visibility = View.INVISIBLE
            reloadButton.setImageResource(R.drawable.ic_reload)
            reloadButton.contentDescription = getString(R.string.action_reload_desc)
        }
    }

    private fun syncSecurityIcon(state: SecurityState) {
        val iconRes = when (state) {
            SecurityState.SECURE -> R.drawable.ic_lock
            SecurityState.INSECURE -> R.drawable.ic_lock_open
            SecurityState.LOCAL -> R.drawable.ic_lock
        }
        securityButton.setImageResource(iconRes)
    }

    private fun syncStatusStrip(tab: BrowserTab, failed: Boolean) {
        val profile = activeProfile ?: return
        profileBadge.text = getString(
            R.string.profile_badge_format,
            profile.name,
            profile.canvasNoiseSeed,
            profile.hardwareConcurrency
        )
        val suffix = buildString {
            if (tab.isDesktopMode) append(getString(R.string.session_desktop_suffix))
            if (!store.javascriptEnabled) append(getString(R.string.session_js_off))
        }
        when {
            failed -> {
                sessionStatus.text = getString(R.string.session_load_failed)
                sessionStatus.setTextColor(ContextCompat.getColor(this, R.color.gf_status_error))
            }
            tab.isTrackingProtectionEnabled -> {
                sessionStatus.text = getString(R.string.session_ready) + suffix
                sessionStatus.setTextColor(ContextCompat.getColor(this, R.color.gf_accent_cyan))
            }
            else -> {
                sessionStatus.text = "Shield OFF$suffix"
                sessionStatus.setTextColor(ContextCompat.getColor(this, R.color.gf_status_wiping))
            }
        }
    }

    private fun setWipingUiState(wiping: Boolean) {
        newIdButton.isEnabled = !wiping
        newIdButton.alpha = if (wiping) 0.55f else 1f
        val dotColor = if (wiping) R.color.gf_status_wiping else R.color.gf_status_active
        statusDot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, dotColor))
        if (wiping) {
            profileBadge.setText(R.string.session_wiping)
            sessionStatus.setTextColor(ContextCompat.getColor(this, R.color.gf_status_wiping))
        }
    }

    private fun updateTabCountBadge() {
        val count = tabs.size
        tabCountText.text = if (count > 99) "∞" else count.coerceAtLeast(0).toString()
    }

    private fun pushProfileToBackground(profile: DeviceProfile) {
        val port = backgroundPort ?: return
        try {
            port.postMessage(
                JSONObject().apply {
                    put("type", "SET_PROFILE")
                    put("profile", profile.toJsonObject())
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to push profile over background port", e)
        }
    }

    private fun hideKeyboard(target: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(target.windowToken, 0)
    }

    override fun onDestroy() {
        geckoView.releaseSession()
        tabs.forEach { it.session.close() }
        tabs.clear()
        activeTab = null
        backgroundPort = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "GhostFox"
        private const val EXTENSION_URI = "resource://android/assets/extension/"
        private const val NATIVE_APP_ID = "ghostfox_profile"
        private const val DESKTOP_FIREFOX_UA =
            "Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0"

        @Volatile
        private var sharedRuntime: GeckoRuntime? = null

        private fun writeStartupConfig(context: Context): String? = try {
            val configFile = File(context.filesDir, "ghostfox-geckoview-config.yaml")
            configFile.writeText(
                """
                prefs:
                  services.settings.load_dump: false
                  services.settings.poll_interval: 0
                  datareporting.healthreport.uploadEnabled: false
                  toolkit.telemetry.enabled: false
                  app.normandy.enabled: false
                """.trimIndent()
            )
            configFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Unable to write GeckoView startup config", e)
            null
        }

        private fun applyContentBlockingPolicy(settings: ContentBlocking.Settings, enabled: Boolean) {
            if (enabled) {
                settings.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                settings.setAntiTracking(
                    ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                )
                settings.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
            } else {
                settings.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                settings.setAntiTracking(ContentBlocking.AntiTracking.NONE)
                settings.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
            }
        }

        private fun getOrCreateRuntime(
            context: Context,
            jsEnabled: Boolean,
            trackingProtectionEnabled: Boolean
        ): GeckoRuntime {
            return sharedRuntime ?: synchronized(this) {
                sharedRuntime ?: run {
                    val appContext = context.applicationContext
                    val contentBlocking = ContentBlocking.Settings.Builder()
                        .apply {
                            if (trackingProtectionEnabled) {
                                enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                                antiTracking(
                                    ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                                )
                                cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                            } else {
                                enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                                antiTracking(ContentBlocking.AntiTracking.NONE)
                                cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                            }
                        }
                        .build()

                    val builder = GeckoRuntimeSettings.Builder()
                        .javaScriptEnabled(jsEnabled)
                        .contentBlocking(contentBlocking)
                        .consoleOutput(false)
                    writeStartupConfig(appContext)?.let { builder.configFilePath(it) }
                    GeckoRuntime.create(appContext, builder.build())
                }.also { sharedRuntime = it }
            }
        }
    }
}
