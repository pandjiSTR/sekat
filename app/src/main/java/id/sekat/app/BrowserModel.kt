package id.sekat.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.WebView
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import id.sekat.app.browser.*
import id.sekat.app.data.Profile
import id.sekat.app.data.ProfileDatabase
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Display(val ticket: Ticket, val page: WebPage, val fullscreen: Boolean)

class BrowserModel(private val app: Application) : AndroidViewModel(app), ComponentCallbacks2 {
    private val database = Room.databaseBuilder(app, ProfileDatabase::class.java, "webview-profiles.db").build()
    private val dao = database.profiles()
    private val engine = BrowserEngine()
    val supported get() = engine.supported
    private val sessions = SessionManager<WebPage>(SystemClock::elapsedRealtime, dispose = WebPage::close)
    private val frames = FrameCache<Bitmap>()
    private var revision by mutableIntStateOf(0)
    private val rows = MutableStateFlow<List<Profile>>(emptyList())
    val profiles = rows.asStateFlow()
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
    private var visible = false
    val requests = SiteRequests(app, viewModelScope, ::interactive, ::report)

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

    private fun write(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                operation()
                val records = dao.all()
                rows.value = records.filter { it.slot != null }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                report("Penyimpanan profil gagal. Coba lagi.")
            } finally {
                busy = false
            }
        }
    }

    fun start() = write {
        // Read only active identities on the first in-place upgrade. Gecko's cleanup journal
        // and site data belong to the old engine and must never be processed by ProfileStore.
        val previous = if (dao.all().isEmpty() && withContext(Dispatchers.IO) {
                app.getDatabasePath("profiles.db").exists()
            }) {
            val old = Room.databaseBuilder(app, ProfileDatabase::class.java, "profiles.db").build()
            try { old.profiles().all() } finally { old.close() }
        } else emptyList()
        val profiles = dao.initialize(previous)
        if (supported) profiles.filter { it.pending }.forEach { clearContext(it) }
    }

    private fun available(id: String) = rows.value.any { it.id == id && !it.pending }
    fun saveIdentity(profile: Profile, name: String, avatarKey: String): Boolean {
        if (busy || profile !in rows.value || (profile.pending && profile.id !in cleared)) return false
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 40 ||
            rows.value.any { it.id != profile.id && it.name.equals(clean, true) }) {
            return false
        }
        val draft = profile.copy(name = clean, avatarKey = avatarKey)
        write {
            if (draft.pending) dao.replace(draft) else dao.update(draft)
        }
        return true
    }

    fun erase(profile: Profile) {
        if (!available(profile.id)) return
        write {
            val pending = profile.markPending()
            dao.update(pending)
            rows.value = rows.value.map { if (it.id == profile.id) pending else it }
            if (screen?.ticket?.tab?.profileId == profile.id) dashboard()
            if (expanded == profile.id) expanded = null
            clearContext(pending)
        }
    }

    private suspend fun clearContext(profile: Profile) {
        check(profile.pending)
        sessions.block(profile.id)
        frames.forget(profile.id)
        revision++
        refreshTabs()
        cleared = cleared - profile.id
        try {
            requests.awaitCancellation(profile.id)
            check(engine.clear(Tab(profile.id)))
            cleared = cleared + profile.id
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            report("Profil diblokir. Tutup aplikasi sepenuhnya lalu buka lagi untuk mengulang penghapusan.")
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
                { frames.remove(it); revision++ }, ::report).also { it.open(url) }
        } catch (failure: Exception) {
            view.destroy()
            throw failure
        }
    }

    private fun refreshTabs() {
        openTabs = sessions.tabs
    }

    private fun select(tab: Tab, full: Boolean, opener: Tab? = null, url: String = HOME): WebPage? {
        if (!supported || busy || !available(tab.profileId)) return null
        val old = screen
        val page = try {
            sessions.show(tab, full, opener) {
                create(tab, opener, url)
            }
        } catch (_: Exception) {
            if (sessions.current == null) dashboard()
            refreshTabs()
            report("Mesin browser tidak dapat dibuka.")
            return null
        }
        if (page == null) {
            chooseTab = true
            report("Kapasitas penuh. Lepas pin atau tutup tab, lalu coba lagi.")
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
        if (!tab.main && sessions[tab] == null) return
        if (select(tab, full) != null && !full) expanded = tab.profileId
    }

    private fun popup(parent: WebPage, url: String) {
        if (!interactive(parent) || origin(url) == null) return
        val id = parent.tab.profileId
        if (sessions.tabs.count { it.profileId == id && !it.main } >= 2 || sessions.full) {
            chooseTab = true
            report("Tutup satu tab dan buka kembali tautannya.")
            return
        }
        select(Tab(id, UUID.randomUUID().toString()), true, parent.tab, url)
    }

    fun dashboard() {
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
            report("Sesi dihentikan oleh mesin browser. Buka kembali profil.")
        }
        release(page.tab)
    }

    fun release(tab: Tab) {
        val wasShown = screen?.ticket?.tab == tab
        val parent = sessions[tab]?.opener
        if (wasShown) {
            requests.cancel()
            screen = null
        }
        sessions.pin(tab, false)
        sessions.release(tab)
        if (!tab.main) frames.remove(tab)
        revision++
        refreshTabs()
        if (wasShown && parent != null) {
            val target = if (sessions[parent] != null) parent else Tab(tab.profileId)
            if (sessions[target] != null) open(target)
        }
    }

    fun pinned(tab: Tab): Boolean {
        revision
        return sessions.isPinned(tab)
    }

    fun pin(tab: Tab) {
        sessions.pin(tab, !sessions.isPinned(tab))
        revision++
    }

    fun snapshot(tab: Tab): FrameCache.Frame<Bitmap>? {
        revision
        return frames[tab]
    }

    fun navigate(address: String) {
        val url = address.trim().let { if ("://" in it) it else "https://$it" }
        if (origin(url) == null) report("Masukkan alamat HTTPS yang valid.")
        else screen?.page?.session?.loadUrl(url)
    }

    // Called by one lifecycle-bound capture loop. Only one outstanding request per view.
    fun capture(display: Display, view: WebView, done: () -> Unit) {
        val page = display.page
        val document = page.document
        val paintEpoch = page.paintEpoch
        fun valid() = visible && sessions.accepts(display.ticket) && page.document == document &&
            page.paintEpoch == paintEpoch && page.painted && page.site != null &&
            view === page.session && view.isAttachedToWindow
        if (!valid() || view.width == 0 || view.height == 0) return done()
        try {
            view.postVisualStateCallback(display.ticket.generation, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    try {
                        if (!valid() || view.width <= 0 || view.height <= 0) return
                        val scale = minOf(1f, 640f / view.width, 1280f / view.height)
                        val bitmap = Bitmap.createBitmap(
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
                        )
                        if (valid() && frames.publish(frame, sessions)) revision++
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
        val page = screen?.page ?: return
        if (!started) page.deactivate()
        else page.activate()
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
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
        database.close()
    }
}
