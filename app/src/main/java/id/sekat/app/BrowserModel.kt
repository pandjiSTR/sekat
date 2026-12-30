package id.sekat.app

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.datastore.preferences.core.*
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import android.webkit.WebView
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import id.sekat.app.browser.*
import id.sekat.app.data.*
import java.util.UUID
import kotlinx.coroutines.*
import java.io.IOException

private val lockKey = booleanPreferencesKey("protect_application")
private val gridKey = booleanPreferencesKey("grid")

data class Display(val ticket: Ticket, val page: WebPage, val fullscreen: Boolean)

class BrowserModel(private val app: Application) : AndroidViewModel(app), ComponentCallbacks2 {
    private val stores get() = app as SekatApplication
    private val dao get() = stores.database.profiles()
    private val engine = BrowserEngine()
    private val capabilities = viewModelScope.async(Dispatchers.Default, start = CoroutineStart.LAZY) { engine.supported }
    var engineSupport by mutableStateOf<Boolean?>(null)
        private set
    val supported get() = engineSupport == true
    var opening by mutableStateOf(false)
        private set
    private var queuedOpen: Job? = null

    fun checkEngine() {
        if (engineSupport == null) viewModelScope.launch { engineSupport = capabilities.await() }
    }

    fun cancelOpen() {
        queuedOpen?.cancel()
        queuedOpen = null
        opening = false
    }
    val liveLimit = BuildConfig.LIVE_LIMIT
    private val sessions = SessionManager<WebPage>(SystemClock::elapsedRealtime, capacity = liveLimit, dispose = WebPage::close)
    private val frames = FrameCache<Bitmap>()
    private var revision by mutableIntStateOf(0)
    private val rows = mutableStateOf<List<Profile>>(emptyList())
    val profiles: State<List<Profile>> = rows
    private val gridMode = mutableStateOf(false)
    val grid: State<Boolean> = gridMode

    fun toggleGrid() {
        viewModelScope.launch {
            try {
                val prefs = app.preferences.edit { it[gridKey] = !(it[gridKey] ?: false) }
                gridMode.value = prefs[gridKey] == true
            }
            catch (_: IOException) { report(tr("Pilihan tampilan gagal disimpan.", "Could not save display mode.")) }
        }
    }
    var ready by mutableStateOf(false)
        private set
    var readyMs = 0L
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var screen by mutableStateOf<Display?>(null)
        private set
    var expanded by mutableStateOf<String?>(null)
        private set
    var openTabs by mutableStateOf<List<Tab>>(emptyList())
        private set
    var chooseTab by mutableStateOf(false)
    var cleared by mutableStateOf(emptySet<String>())
        private set
    private var visible by mutableStateOf(false)
    val requests = SiteRequests(app, viewModelScope, ::interactive, ::report)
    val previewBounds = mutableMapOf<Tab, androidx.compose.ui.geometry.Rect>()
    var transitionFrom by mutableStateOf<Pair<Tab, androidx.compose.ui.geometry.Rect>?>(null)

    var monitorIds by mutableStateOf(emptySet<String>())
        private set
    var monitoring by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    var monitorFull by mutableStateOf(false)
        private set
    var focusId by mutableStateOf<String?>(null)
        private set
    var previews by mutableStateOf(emptyMap<Tab, Display>())
        private set
    var theme by mutableStateOf("system")
        private set
    var mode by mutableStateOf("focus")
        private set
    var reduced by mutableStateOf(false)
        private set
    var requiresUnlock by mutableStateOf(false)
        private set
    var appLocked by mutableStateOf(false)
        private set
    private var unlocked by mutableStateOf(emptySet<String>())
    val canRender get() = visible && !appLocked && !paused

    fun locked(profile: Profile) = appLocked || (profile.protectedAccess && profile.id !in unlocked)
    private fun hide(id: String) {
        if (screen?.ticket?.tab?.profileId == id) dashboard()
        if (expanded == id) expanded = null
        stopWatching(setOf(Tab(id)))
        sessions.hide(id)
        frames.forget(id)
        revision++
        refreshTabs()
    }

    private fun invalidateProfileFrames(id: String) {
        for (tab in sessions.tabs) {
            if (tab.profileId == id) sessions[tab]?.suppressCapture()
        }
        if (transitionFrom?.first?.profileId == id) transitionFrom = null
        frames.forget(id)
        revision++
    }

    fun lockNow() {
        cancelOpen()
        transitionFrom = null
        if (requiresUnlock) {
            appLocked = true
            dashboard()
            stopWatching()
            sessions.tabs.forEach(sessions::release)
            frames.clear()
            refreshTabs()
            message = null
            chooseTab = false
            revision++
        }
        unlocked = emptySet()
        rows.value.filter { it.protectedAccess }.forEach { hide(it.id) }
    }

    internal fun authenticated(id: String?) {
        if (!visible) return
        if (id == null) {
            appLocked = false
            for (row in rows.value) sessions.pin(Tab(row.id), row.pinned && !row.pending && !locked(row))
        }
        else if (!appLocked && rows.value.any { it.id == id && it.protectedAccess && !it.pending }) {
            unlocked = unlocked + id
            sessions.pin(Tab(id), rows.value.single { it.id == id }.pinned)
        }
    }

    fun protect(profile: Profile, enabled: Boolean) {
        if (busy || !available(profile.id) || profile !in rows.value) return
        unlocked = unlocked - profile.id
        if (enabled) hide(profile.id)
        write { dao.update(profile.copy(protectedAccess = enabled)) }
    }

    internal fun setAppProtection(enabled: Boolean) {
        write {
            app.preferences.edit { it[lockKey] = enabled }
            requiresUnlock = enabled
            if (enabled) lockNow() else appLocked = false
        }
    }

    fun preference(key: String, value: String) {
        if (appLocked) return
        viewModelScope.launch {
            try {
                val prefs = app.preferences.edit { it[stringPreferencesKey(key)] = value }
                applyPreferences(prefs)
            } catch (_: IOException) {
                report(tr("Preferensi gagal disimpan.", "Could not save preferences."))
            }
        }
    }

    private fun applyPreferences(prefs: Preferences) {
        theme = prefs[stringPreferencesKey("theme")] ?: "system"
        mode = prefs[stringPreferencesKey("monitor")] ?: "focus"
        reduced = prefs[stringPreferencesKey("motion")] == "off"
        english = prefs[stringPreferencesKey("language")] == "en"
    }

    fun addToMonitor(ids: Set<String>) {
        val entries = ids.filter(::available).map(::MonitorEntry)
        if (entries.isEmpty()) return
        write({ showMonitor(true, entries.first().profileId) }) { dao.join(entries) }
    }

    fun removeMonitor(id: String) {
        if (id !in monitorIds || appLocked) return
        write {
            dao.leave(id)
            stopWatching(setOf(Tab(id)))
            if (focusId == id) focusId = null
        }
    }

    fun showMonitor(show: Boolean, focus: String? = null) {
        dashboard()
        stopWatching()
        monitoring = show
        if (focus != null) focusId = focus
    }

    fun focus(id: String) {
        if (id in monitorIds && available(id)) {
            focusId = id
        }
    }

    fun pause(value: Boolean) {
        paused = value
        if (value) stopWatching()
    }

    private fun stopWatching(tabs: Set<Tab> = previews.keys) {
        monitorFull = false
        for (tab in tabs) {
            sessions.unwatch(tab)
            previews[tab]?.page?.deactivate()
        }
        previews = previews - tabs
    }

    fun watchVisible(ids: List<String>) {
        if (!monitoring || !canRender || screen != null || !supported || busy) return
        val targets = ids.distinct().filter { it in monitorIds && available(it) }.take(liveLimit).map { Tab(it) }
        stopWatching(previews.keys - targets.toSet())
        for (tab in targets) {
            if (tab in previews) continue
            try {
                val ticket = sessions.watch(tab) {
                    create(tab, null, rows.value.single { it.id == tab.profileId }.homepage)
                }
                if (ticket == null) {
                    if (sessions.full) monitorFull = true
                    continue
                }
                val page = checkNotNull(sessions[tab])
                page.activate()
                previews = previews + (tab to Display(ticket, page, false))
            } catch (_: Exception) {
                report(tr("Pratinjau tidak dapat dimulai.", "Could not start preview."))
            }
        }
        refreshTabs()
    }

    fun preview(tab: Tab): Display? = if (monitoring) previews[tab]
        else screen?.takeIf { it.ticket.tab == tab && !it.fullscreen }

    init {
        app.registerComponentCallbacks(this)
        start()
        viewModelScope.launch {
            while (isActive) {
                delay(5000)
                sessions.trim()
                refreshTabs()
            }
        }
    }

    private fun report(text: String) { message = text }
    private fun interactive(page: WebPage): Boolean {
        val shown = screen ?: return false
        return visible && shown.fullscreen && shown.page === page && sessions.accepts(shown.ticket)
    }

    private fun write(onSaved: () -> Unit = {}, startup: Boolean = false, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                operation()
                val (records, members) = if (startup) initialize() else dao.all() to dao.monitored()
                monitorIds = members.toSet()
                rows.value = records.filter { it.slot != null }
                for (item in rows.value) sessions.pin(Tab(item.id), item.pinned && !item.pending && !locked(item))
                if (startup) readyMs = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
                ready = true
                revision++
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                report(tr("Penyimpanan profil gagal. Coba lagi.", "Could not save profiles. Try again."))
            } finally {
                busy = false
            }
        }
    }

    fun start() = write(startup = true) {}

    private suspend fun initialize(): Pair<List<Profile>, List<String>> {
        // Application already started both reads. Avoid another main-thread dispatch.
        val loaded = stores.takeInitialProfiles() ?: withContext(Dispatchers.IO) {
            initialRows() to dao.monitored()
        }
        val prefs = stores.takeInitialSettings()
        applyPreferences(prefs)
        gridMode.value = prefs[gridKey] == true
        requiresUnlock = prefs[lockKey] == true
        appLocked = requiresUnlock
        val pending = loaded.first.filter { it.pending }
        if (pending.isNotEmpty()) {
            engineSupport = capabilities.await()
            if (supported) {
                pending.forEach { clearContext(it) }
                return dao.all() to dao.monitored()
            }
        }
        return loaded
    }

    private suspend fun initialRows(): List<Profile> {
        // Read only active identities on the first in-place upgrade. Gecko's cleanup journal
        // and site data belong to the old engine and must never be processed by ProfileStore.
        val previous = if (app.getDatabasePath("profiles.db").exists()) {
            val old = Room.databaseBuilder(app, ProfileDatabase::class.java, "profiles.db")
                .addMigrations(PROFILE_MIGRATION, MONITOR_MIGRATION, CLEANUP_MIGRATION).build()
            try { old.profiles().all() } finally { old.close() }
        } else emptyList()
        return dao.initialize(previous)
    }

    private fun available(id: String) = rows.value.any { it.id == id && !it.pending && !locked(it) }
    fun save(profile: Profile?, draft: ProfileDraft, onSaved: () -> Unit = {}): Boolean {
        if (appLocked || (profile != null && locked(profile)) || !ready || busy || draft.error(rows.value, profile) != null ||
            (profile != null && profile.pending && profile.id !in cleared)) return false
        val batch = draft.build(rows.value, profile)
        write(onSaved) {
            dao.save(batch, creating = profile == null)
            if (profile?.pending == true) cleared = cleared - profile.id
        }
        return true
    }

    fun discard(profile: Profile) {
        if (profile !in rows.value || !profile.pending || profile.id !in cleared) return
        write {
            dao.discard(profile)
            cleared = cleared - profile.id
        }
    }

    fun pin(ids: Set<String>, enabled: Boolean) {
        if (ids.isNotEmpty()) write { dao.pin(ids.filter(::available), enabled) }
    }

    fun erase(profile: Profile, action: Cleanup) {
        if (!supported || !available(profile.id) || profile !in rows.value || action == Cleanup.REVIEW) return
        write {
            val pending = profile.markPending(action)
            dao.beginErase(pending)
            rows.value = rows.value.map { if (it.id == profile.id) pending else it }
            unlocked = unlocked - profile.id
            if (screen?.ticket?.tab?.profileId == profile.id) dashboard()
            if (expanded == profile.id) expanded = null
            clearContext(pending)
        }
    }

    private suspend fun clearContext(profile: Profile) {
        check(profile.pending)
        stopWatching(setOf(Tab(profile.id)))
        sessions.block(profile.id)
        frames.forget(profile.id)
        revision++
        refreshTabs()
        cleared = cleared - profile.id
        try {
            requests.awaitCancellation(profile.id)
            check(engine.clear(Tab(profile.id)))
            when (profile.cleanup) {
                Cleanup.RESET -> dao.save(listOf(profile), creating = false)
                Cleanup.DELETE -> dao.discard(profile)
                Cleanup.REVIEW -> cleared = cleared + profile.id
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            report(tr("Profil diblokir. Tutup aplikasi sepenuhnya lalu buka lagi untuk mengulang penghapusan.", "Profile blocked. Close the app completely and reopen it to retry deletion."))
        }
    }

    fun retryCleanup() = write {
        dao.all().filter { it.pending }.forEach { clearContext(it) }
    }

    private fun create(tab: Tab, opener: Tab?, url: String): WebPage {
        val context = MutableContextWrapper(app)
        val view = engine.create(tab, context)
        return try {
            WebPage(tab, opener, view, context, requests, ::interactive, ::popup, ::closed,
                { frames.remove(it); revision++ }, ::invalidateProfileFrames, ::report).also { it.open(url) }
        } catch (failure: Exception) {
            view.destroy()
            throw failure
        }
    }

    private fun refreshTabs() {
        openTabs = sessions.tabs
    }

    private fun select(tab: Tab, full: Boolean, opener: Tab? = null, url: String? = null): WebPage? {
        if (!supported || busy || !available(tab.profileId)) return null
        stopWatching()
        val old = screen
        val page = try {
            sessions.show(tab, full, opener) {
                create(tab, opener, url ?: rows.value.single { it.id == tab.profileId }.homepage)
            }
        } catch (_: Exception) {
            if (sessions.current == null) dashboard()
            refreshTabs()
            report(tr("Mesin browser tidak dapat dibuka.", "Could not start the browser."))
            return null
        }
        if (page == null) {
            chooseTab = true
            report(tr("Kapasitas penuh. Lepas pin atau tutup tab, lalu coba lagi.", "Tab limit reached. Unpin or close a tab and try again."))
            return null
        }
        requests.cancel()
        if (old != null && old.page !== page) old.page.deactivate()
        if (visible) page.activate() else page.deactivate()
        screen = Display(requireNotNull(sessions.current), page, full)
        refreshTabs()
        return page
    }

    fun open(tab: Tab, full: Boolean = true) {
        cancelOpen()
        if (engineSupport == null) {
            if (!visible || busy || !available(tab.profileId)) return
            opening = true
            queuedOpen = viewModelScope.launch {
                engineSupport = capabilities.await()
                opening = false
                queuedOpen = null
                if (visible && supported && !busy && available(tab.profileId)) open(tab, full)
            }
            return
        }
        if (!tab.main && sessions[tab] == null) return
        val rect = if (full && preview(tab) != null) previewBounds[tab] else null
        if (select(tab, full) == null) return
        if (!full) expanded = tab.profileId
        if (full) transitionFrom = rect?.let { tab to it }
    }

    fun openTab(profileId: String) {
        val current = screen?.page ?: return
        if (current.tab.profileId != profileId) return
        val profile = rows.value.singleOrNull { it.id == profileId && !it.pending } ?: return
        popup(current, profile.homepage)
    }

    private fun popup(parent: WebPage, url: String) {
        if (!interactive(parent) || origin(url) == null) return
        val id = parent.tab.profileId
        if (sessions.tabs.count { it.profileId == id && !it.main } >= 2 || sessions.full) {
            chooseTab = true
            report(tr("Tutup satu tab dan buka kembali tautannya.", "Close a tab and open the link again."))
            return
        }
        select(Tab(id, UUID.randomUUID().toString()), true, parent.tab, url)
    }

    fun dashboard() {
        cancelOpen()
        // Closing the whole browser has no expanded card to animate back to.
        transitionFrom = null
        requests.cancel()
        screen?.page?.deactivate()
        sessions.leave()
        screen = null
        expanded = null
    }

    fun togglePreview(id: String) {
        if (expanded == id) dashboard() else open(Tab(id), false)
    }

    fun back() {
        val shown = screen ?: return
        when {
            !shown.fullscreen -> dashboard()
            shown.page.back -> shown.page.session.goBack()
            !shown.ticket.tab.main -> release(shown.ticket.tab)
            expanded == shown.ticket.tab.profileId -> open(shown.ticket.tab, false)
            else -> dashboard()
        }
    }

    private fun closed(page: WebPage, crash: Boolean) {
        if (sessions[page.tab] !== page) return
        if (crash) {
            frames.remove(page.tab)
            revision++
            report(tr("Sesi dihentikan oleh mesin browser. Buka kembali profil.", "The browser stopped this session. Reopen the profile."))
        }
        release(page.tab, forced = true)
    }

    fun hasChildren(tab: Tab) = sessions.hasChildren(tab)

    fun release(tab: Tab, forced: Boolean = false) {
        if (!forced && sessions.hasChildren(tab)) {
            chooseTab = true
            report(tr("Tutup tab anak terlebih dahulu.", "Close the child tabs first."))
            return
        }
        val wasShown = screen?.ticket?.tab == tab
        val parent = sessions[tab]?.opener
        if (wasShown) {
            requests.cancel()
            screen = null
        }
        stopWatching(setOf(tab))
        sessions.release(tab)
        if (!tab.main) frames.remove(tab)
        revision++
        refreshTabs()
        if (wasShown && parent != null) {
            val target = if (sessions[parent] != null) parent else Tab(tab.profileId)
            if (sessions[target] != null) open(target)
        }
    }

    fun snapshot(tab: Tab): FrameCache.Frame<Bitmap>? {
        revision
        return if (available(tab.profileId)) frames[tab] else null
    }

    fun sessionSite(tab: Tab): String? {
        revision
        return if (available(tab.profileId)) sessions[tab]?.site else null
    }

    fun navigate(address: String) {
        val url = browserAddress(address)
        if (origin(url) == null) report(tr("Masukkan alamat HTTPS yang valid.", "Enter a valid HTTPS address."))
        else screen?.page?.session?.loadUrl(url)
    }

    // Called by one lifecycle-bound capture loop. Only one outstanding request per view.
    fun capture(display: Display, view: WebView, done: () -> Unit) {
        val page = display.page
        val document = page.document
        val paintEpoch = page.paintEpoch
        fun valid() = visible && available(page.tab.profileId) && page.captureAllowed && sessions.accepts(display.ticket) && page.document == document &&
            page.paintEpoch == paintEpoch && page.painted && page.site != null &&
            view === page.session && view.isAttachedToWindow
        if (!valid() || view.width == 0 || view.height == 0) return done()
        try {
            view.postVisualStateCallback(display.ticket.generation, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    try {
                        if (!valid() || view.width <= 0 || view.height <= 0) return
                        val thumbnail = !display.fullscreen && monitoring &&
                            view.height < 180 * view.resources.displayMetrics.density
                        val maxWidth = if (thumbnail) 320f else 640f
                        val scale = minOf(1f, maxWidth / view.width, (2 * maxWidth) / view.height)
                        val bitmap = createBitmap(
                            (view.width * scale).toInt().coerceAtLeast(1),
                            (view.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        val canvas = Canvas(bitmap)
                        canvas.scale(scale, scale)
                        canvas.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat())
                        view.draw(canvas)
                        val frame = FrameCache.Frame(
                            display.ticket, bitmap, bitmap.allocationByteCount,
                            System.currentTimeMillis(), SystemClock.elapsedRealtime(),
                            site = page.site,
                        )
                        if (valid() && frames.publish(frame, sessions)) {
                            bitmap.prepareToDraw()
                            revision++
                        }
                    } catch (_: RuntimeException) {
                        // Keep the last timestamped snapshot when a surface cannot be drawn.
                    } finally {
                        done()
                    }
                }
            })
        } catch (_: IllegalStateException) {
            done()
        }
    }

    fun visibility(started: Boolean) {
        visible = started
        if (!started) {
            stopWatching()
            lockNow()
        }
        val page = screen?.page ?: return
        if (!started) page.deactivate()
        else page.activate()
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            if (monitoring) pause(true)
            stopWatching()
            sessions.trim(pressure = true)
            frames.clear()
            revision++
            refreshTabs()
        }
    }
    override fun onLowMemory() = onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    override fun onCleared() {
        app.unregisterComponentCallbacks(this)
        requests.cancel()
        sessions.tabs.forEach(sessions::release)
        frames.clear()
    }
}
