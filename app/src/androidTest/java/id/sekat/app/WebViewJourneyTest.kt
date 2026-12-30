package id.sekat.app

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.FrameMetrics
import android.view.Window
import android.view.MotionEvent
import android.os.SystemClock
import android.webkit.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.drawToBitmap
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.allowHardware
import id.sekat.app.browser.Tab
import id.sekat.app.data.Profile
import id.sekat.app.data.ProfileDraft
import id.sekat.app.data.ProfileDatabase
import id.sekat.app.data.PROFILE_MIGRATION
import id.sekat.app.data.MONITOR_MIGRATION
import id.sekat.app.data.CLEANUP_MIGRATION
import id.sekat.app.data.Cleanup
import id.sekat.app.browser.BrowserEngine
import java.util.UUID
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** Ordered am instrument invocations, each in a fresh process on one disposable AVD. */
class WebViewJourneyTest {
    companion object {
        @BeforeClass @JvmStatic fun prepareScreenshots() {
            // The secure window remains protected. Only this test process needs Canvas-readable images.
            SingletonImageLoader.setSafe { context ->
                ImageLoader.Builder(context).allowHardware(false).build()
            }
        }
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var model: BrowserModel
    private val origin = "https://sekat.test"
    private val probe by lazy {
        InstrumentationRegistry.getInstrumentation().context.assets.open("probe.html")
            .bufferedReader().use { it.readText() }
    }

    private fun <T> main(block: () -> T) = ui.runOnUiThread(block)
    private fun await(condition: () -> Boolean) {
        ui.waitUntil(timeoutMillis = 30_000) { main(condition) }
    }
    private fun profile(slot: Int) = model.profiles.value.single { it.slot == slot }
    private fun text(label: String) = ui.onNodeWithText(label).performClick()
    private fun icon(label: String) = ui.onNodeWithContentDescription(label).performClick()

    @Before fun launch() {
        android.util.Log.i("SekatJourney", "stage=activity")
        model = main { ViewModelProvider(ui.activity)[BrowserModel::class.java] }
        await { !model.busy && model.ready && model.profiles.value.size >= 2 }
        android.util.Log.i("SekatJourney", "stage=profiles")
        await { model.engineSupport != null }
        check(model.supported) { "MULTI_PROFILE unavailable" }
        check(profile(0).id != profile(1).id)
        check(main { model.openTabs.isEmpty() })
    }

    private fun load(owner: Profile, child: Boolean = false): WebView {
        val html = probe
        // A reused WebView can still be marked painted for its previous document.
        val target = "$origin/?visit=${UUID.randomUUID()}"
        var committed = false
        var finished = false
        val view = main {
            if (child) model.openTab(owner.id) else model.open(Tab(owner.id))
            val page = checkNotNull(model.screen).page
            check(page.tab.profileId == owner.id && page.tab.main != child)
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            check(WebViewCompat.getProfile(page.session).name == owner.id)
            check(WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE))
            check(WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST))
            WebViewCompat.getProfile(page.session).serviceWorkerController.setServiceWorkerClient(
                object : ServiceWorkerClient() {
                    override fun shouldInterceptRequest(request: WebResourceRequest) = workerResponse(request)
                }
            )
            page.session
        }
        await { view.isAttachedToWindow }
        val client = main { view.webViewClient }
        main {
            view.stopLoading()
            // Supply only the fixture response. Forward real navigation events to Sekat.
            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (request.url.toString() != target) return workerResponse(request)
                    return WebResourceResponse("text/html", "UTF-8", 200, "OK",
                        mapOf("Cache-Control" to "no-store"), html.byteInputStream())
                }
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) =
                    client.onPageStarted(view, url, favicon)
                override fun onPageCommitVisible(view: WebView, url: String) {
                    client.onPageCommitVisible(view, url)
                    if (url == target) committed = true
                }
                override fun onPageFinished(view: WebView, url: String) {
                    client.onPageFinished(view, url)
                    if (url == target) finished = true
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) =
                    client.onReceivedError(view, request, error)
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) =
                    client.doUpdateVisitedHistory(view, url, isReload)
            }
            model.navigate(target)
        }
        try {
            await {
                val page = model.screen?.page
                committed && finished && view.url == target && page?.session === view &&
                    page.site == origin && page.painted && !page.loading
            }
        } catch (timeout: ComposeTimeoutException) {
            val state = main {
                val page = model.screen?.page
                "attached=${view.isAttachedToWindow} target=${view.url == target} committed=$committed finished=$finished " +
                    "loading=${page?.loading} failed=${page?.failed} painted=${page?.painted}"
            }
            error("Fixture navigation timeout: $state")
        } finally {
            main { view.webViewClient = client }
        }
        check(js(view, "location.origin === '$origin' && typeof checkStorage === 'function'") == "true")
        return view
    }

    private fun js(view: WebView, script: String): String {
        val result = CompletableFuture<String>()
        main { view.evaluateJavascript(script) { result.complete(it) } }
        return result.get(10, TimeUnit.SECONDS)
    }

    private fun workerResponse(request: WebResourceRequest): WebResourceResponse? {
        val marker = when (request.url.toString()) {
            "$origin/worker-A.js" -> "A"
            "$origin/worker-B.js" -> "B"
            else -> return null
        }
        val script = "self.onmessage = e => e.ports[0].postMessage('$marker')"
        return WebResourceResponse("application/javascript", "UTF-8", script.byteInputStream())
    }

    private fun outcome(view: WebView, key: String, expected: String) {
        var result = ""
        ui.waitUntil(timeoutMillis = 30_000) {
            result = js(view, "window.$key").trim('"')
            result != "pending"
        }
        check(result == expected) { "$key expected $expected, got $result" }
    }

    private fun worker(view: WebView, owner: String?, install: Boolean = false) {
        val expected = owner?.let { "'$it'" } ?: "null"
        js(view, "void inspectWorker($expected, $install)")
        outcome(view, "workerResult", "passed")
    }

    @Test fun serviceWorkers() {
        val first = load(profile(0))
        worker(first, "A", true)
        val second = load(profile(1))
        worker(second, "B", true)
        main { model.open(Tab(profile(0).id)) }
        worker(first, "A")
    }

    private fun location(owner: Profile, allow: Boolean, granted: Boolean) {
        val view = load(owner)
        js(view, "requestLocation()")
        await { model.requests.pending != null }
        main {
            val pending = checkNotNull(model.requests.pending)
            check(pending.page.session === view && pending.site == origin)
            check(pending.page.tab.profileId == owner.id)
            check(pending.action == id.sekat.app.browser.SiteRequests.Action.LOCATION)
        }
        text(if (allow) "Izinkan" else "Batal")
        outcome(view, "locationResult", if (granted) "granted" else "denied")
    }

    @Test fun locationIsolation() {
        check(model.requests.locationGranted())
        location(profile(0), allow = true, granted = true)
        location(profile(1), allow = false, granted = false)
    }

    @Test fun locationReversed() {
        check(model.requests.locationGranted())
        location(profile(1), allow = true, granted = true)
        location(profile(0), allow = false, granted = false)
    }

    @Test fun locationRevoked() {
        check(!model.requests.locationGranted())
        location(profile(0), allow = true, granted = false)
        location(profile(1), allow = true, granted = false)
    }

    private fun storage(view: WebView, owner: String?, write: Boolean = false) {
        val expected = owner?.let { "'$it'" } ?: "null"
        js(view, "void checkStorage($expected, $write)")
        var verdict = ""
        ui.waitUntil(timeoutMillis = 20_000) {
            verdict = js(view, "window.verdict").trim('"')
            verdict != "pending"
        }
        check(verdict == "passed") { "Storage check failed: $verdict" }
        if (write) main {
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            WebViewCompat.getProfile(view).cookieManager.flush()
        }
    }

    private fun save(name: String, image: Bitmap) {
        File(ui.activity.cacheDir, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun isolateAndSwitch() {
        android.util.Log.i("SekatJourney", "stage=dashboard")
        check(model.profiles.value.size == 2)
        val a = profile(0)
        val b = profile(1)
        ui.onNodeWithText(a.name).assertIsDisplayed()
        ui.onNodeWithText(b.name).assertIsDisplayed()
        ui.onNodeWithTag("nav-Profil").assertIsSelected()
        ui.onNodeWithTag("nav-Monitor").assertIsNotSelected()
        ui.onNodeWithText("Periksa perangkat").assertDoesNotExist()
        val avatars = (0..1).map { slot ->
            ui.onNodeWithTag("avatar-$slot", useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInWindow
        }
        var dashboard: Bitmap? = null
        ui.waitUntil(timeoutMillis = 15_000) {
            val screen = main { ui.activity.window.decorView.drawToBitmap() }
            val loaded = avatars.all { bounds ->
                val colors = mutableSetOf<Int>()
                for (x in bounds.left.toInt() until bounds.right.toInt() step 4) {
                    for (y in bounds.top.toInt() until bounds.bottom.toInt() step 4) {
                        colors.add(screen.getPixel(x, y))
                    }
                }
                colors.size > 32
            }
            if (loaded) dashboard = screen else screen.recycle()
            loaded
        }
        save("dashboard", checkNotNull(dashboard))
        android.util.Log.i("SekatJourney", "stage=storage")
        val first = load(a)
        ui.onNodeWithTag("address-bar").performClick()
        val signInHelp = ui.onNodeWithText("Masuk ke Muse.ai")
        signInHelp.assertDoesNotExist()
        ui.onNodeWithTag("address-input").performTextReplacement("https://muse.ai/")
        signInHelp.assertExists()
        ui.onNodeWithTag("address-input").performTextReplacement("muse.ai/login")
        signInHelp.assertExists()
        ui.onNodeWithTag("address-input").performTextReplacement("https://muse.ai.sekat.test/")
        signInHelp.assertDoesNotExist()
        text("Batal")
        storage(first, null)
        storage(first, "A", write = true)
        check(js(first, "window.alive = true") == "true")
        val second = load(b)
        storage(second, null)
        storage(second, "B", write = true)
        android.util.Log.i("SekatJourney", "stage=switch")
        repeat(10) { index ->
            val toA = index % 2 == 0
            text(if (toA) b.name else a.name)
            text(if (toA) a.name else b.name)
            val target = if (toA) first else second
            await { model.screen?.page?.session === target && target.isAttachedToWindow }
            storage(target, if (toA) "A" else "B")
        }
        icon("Kembali ke profil")
        android.util.Log.i("SekatJourney", "stage=preview")
        icon("Lihat pratinjau ${a.name}")
        val tab = Tab(a.id)
        await {
            val frame = model.snapshot(tab)
            frame != null && frame.liveFor(model.screen?.ticket, SystemClock.elapsedRealtime()) > 0 &&
                frame.pixels.getPixel(frame.pixels.width / 2, frame.pixels.height / 2) == 0xff146d58.toInt()
        }
        save("preview", main { checkNotNull(model.snapshot(tab)).pixels })
        android.util.Log.i("SekatJourney", "stage=fullscreen")
        ui.onNodeWithContentDescription("Pratinjau hanya-baca").performTouchInput { click() }
        await { model.screen?.fullscreen == true && model.screen?.page?.session === first }
        check(js(first, "window.alive === true && window.touches === 0") == "true")
        main {
            model.openTab(a.id)
            val child = checkNotNull(model.screen).page
            check(!child.tab.main && child.opener == tab)
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            check(WebViewCompat.getProfile(child.session).name == a.id)
            model.release(child.tab)
            check(model.screen?.page?.session === first)
        }
        check(main { model.save(a, ProfileDraft("A baru", a.avatarKey, "Pribadi")) })
        await { !model.busy && profile(0).name == "A baru" }
        check(profile(0).id == a.id)
    }

    @Test fun linkTabsAndBack() {
        val owner = profile(0)
        val first = load(owner)
        val parent = Tab(owner.id)
        js(first, """(() => {
            const draft = document.createElement('textarea');
            draft.id = 'draft'; draft.value = 'still here'; document.body.append(draft);
            const anchor = document.createElement('a');
            anchor.href = '/child'; anchor.target = '_blank'; anchor.innerText = 'open';
            anchor.style.cssText = 'position:fixed;inset:0;display:block;z-index:10;background:white';
            document.body.append(anchor);
        })()""")
        val drawn = CountDownLatch(1)
        main {
            first.postVisualStateCallback(1L, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) { drawn.countDown() }
            })
        }
        check(drawn.await(15, TimeUnit.SECONDS))
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int) = main {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                first.width / 2f, first.height / 2f, 0)
            try { first.dispatchTouchEvent(event) } finally { event.recycle() }
        }
        touch(MotionEvent.ACTION_DOWN)
        SystemClock.sleep(100)
        touch(MotionEvent.ACTION_UP)
        await { model.requests.pending?.page?.session === first }
        check(main { model.openTabs == listOf(parent) })
        text("Lanjutkan")
        await {
            val page = model.screen?.page
            page?.opener == parent && (page.session.url == "$origin/child" || page.session.originalUrl == "$origin/child")
        }
        main {
            val child = checkNotNull(model.screen).page
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            check(WebViewCompat.getProfile(child.session).name == owner.id)
            check(model.hasChildren(parent))
            model.openTab(owner.id)
            check(model.openTabs.size == 3 && model.screen?.page?.opener == child.tab)
            model.openTab(owner.id)
            check(model.chooseTab && model.openTabs.size == 3)
        }
        text("Selesai")
        main {
            model.back()
            check(model.screen?.page?.opener == parent)
            model.back()
            check(model.screen?.page?.session === first && model.openTabs == listOf(parent))
        }
        await { first.isAttachedToWindow }
        check(js(first, "document.getElementById('draft').value === 'still here'") == "true")
        storage(first, "A")
    }

    @Test fun childLogoutClearsProfileFrames() {
        val a = profile(0)
        val b = profile(1)
        val parent = Tab(a.id)
        val other = Tab(b.id)
        load(b)
        await { model.snapshot(other) != null }
        val first = load(a)
        await { model.snapshot(parent) != null }
        val child = load(a, child = true)
        val tab = main { checkNotNull(model.screen).ticket.tab }
        check(js(child, "history.pushState({}, '', '/logout'); location.pathname") == "\"/logout\"")
        await { model.screen?.page?.captureAllowed == false }
        main {
            check(model.snapshot(parent) == null && model.snapshot(other) != null)
            model.release(tab)
            check(model.screen?.page?.session === first && model.screen?.page?.captureAllowed == false)
        }
        await { first.isAttachedToWindow }
        storage(first, "A")
        check(main { model.snapshot(parent) == null })
        load(a)
        await { model.snapshot(parent)?.ticket == model.screen?.ticket && model.screen != null }
    }

    @Test fun restartAndErase() {
        val a = profile(0)
        check(a.name == "A baru")
        val second = load(profile(1))
        storage(second, "B")
        worker(second, "B")
        val first = load(a)
        storage(first, "A")
        worker(first, "A")
        icon("Kembali ke profil")
        icon("Lihat pratinjau ${a.name}")
        await { model.snapshot(Tab(a.id))?.ticket == model.screen?.ticket && model.screen != null }
        icon("Menu ${a.name}")
        text("Hapus data profil")
        text("Batal")
        check(!profile(0).pending)
        icon("Menu ${a.name}")
        text("Hapus data profil")
        text("Hapus data")
        await { !model.busy && (profile(0).pending || profile(0).id != a.id) }
        File(ui.activity.cacheDir, "retired-profile").writeText(a.id)
        main {
            check(model.snapshot(Tab(a.id)) == null)
            check(model.openTabs.none { it.profileId == a.id })
            model.open(Tab(a.id))
            check(model.screen == null)
        }
        text(profile(1).name)
        storage(main { checkNotNull(model.screen).page.session }, "B")
    }

    @Test fun beginInterruptedCleanup() {
        main { check(model.save(null, ProfileDraft("Recovery", "chef", count = 2))) }
        await { !model.busy && model.profiles.value.size == 4 }
        val reset = profile(2)
        val delete = profile(3)
        storage(load(reset), "reset", write = true)
        storage(load(delete), "delete", write = true)
        val dao = (ui.activity.application as SekatApplication).database.profiles()
        // Stop exactly after the real database transactions, before calling ProfileStore.
        runBlocking {
            dao.beginErase(reset.markPending(Cleanup.RESET))
            dao.beginErase(delete.markPending(Cleanup.DELETE))
            check(dao.all().count { it.pending } == 2)
        }
        File(ui.activity.cacheDir, "cleanup-ids").writeText("${reset.id}\n${delete.id}")
    }

    @Test fun finishInterruptedCleanup() {
        val ids = File(ui.activity.cacheDir, "cleanup-ids").readLines()
        val replacement = profile(2)
        check(ids.size == 2 && model.profiles.value.size == 3)
        check(replacement.id !in ids && replacement.name == "Recovery 01" && !replacement.pending)
        main {
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            val names = ProfileStore.getInstance().allProfileNames
            check(ids.none { it in names })
            check(model.profiles.value.none { it.id in ids || it.pending })
            model.erase(replacement, Cleanup.DELETE)
        }
        await { !model.busy && model.profiles.value.size == 2 }
        storage(load(profile(1)), "B")
    }

    @Test fun migrateProfileMetadata() {
        val context = ui.activity.applicationContext
        val name = "migration-${UUID.randomUUID()}.db"
        val active = Profile(UUID.randomUUID().toString(), 0, "Satu", "astronaut")
        val blocked = Profile(UUID.randomUUID().toString(), 1, "Dua", "glasses", pending = true)
        // Create only a private copy of the v1 metadata schema. Never touch browser data.
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE Profile (id TEXT NOT NULL PRIMARY KEY, slot INTEGER, " +
                "name TEXT NOT NULL, avatarKey TEXT NOT NULL, pending INTEGER NOT NULL)")
            db.execSQL("CREATE UNIQUE INDEX index_Profile_slot ON Profile (slot)")
            for (item in listOf(active, blocked)) {
                db.execSQL("INSERT INTO Profile VALUES (?,?,?,?,?)",
                    arrayOf<Any>(item.id, checkNotNull(item.slot), item.name, item.avatarKey, if (item.pending) 1 else 0))
            }
            db.version = 1
        }
        val db = Room.databaseBuilder(context, ProfileDatabase::class.java, name)
            .addMigrations(PROFILE_MIGRATION, MONITOR_MIGRATION, CLEANUP_MIGRATION).build()
        try {
            runBlocking {
                val dao = db.profiles()
                check(dao.initialize(emptyList()) == listOf(active, blocked))
                dao.discard(blocked)
                val pending = active.markPending()
                dao.update(pending)
                dao.discard(pending)
                check(dao.initialize(listOf(active)).isEmpty())
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun createBatch() {
        check(model.profiles.value.size == 2)
        check(main { !model.locked(profile(0)) })
        icon("Tambah profil")
        text("Banyak")
        ui.onNodeWithText("Nama harus berisi 1–40 karakter, termasuk nomor.").assertDoesNotExist()
        ui.onNodeWithText("Isi awalan nama untuk melihat contoh.").assertExists()
        icon("Astronaut")
        ui.onNodeWithTag("draft-name").performTextReplacement("Tim")
        ui.onNodeWithTag("draft-count").performTextReplacement("1")
        ui.onNodeWithText("Isi minimal 2 profil atau pilih Satu.").assertExists()
        ui.onNodeWithTag("draft-count").performTextReplacement("48")
        ui.onNodeWithTag("draft-group").performTextReplacement("Kerja")
        ui.onNodeWithTag("draft-home").performTextReplacement("https://sekat.test/start")
        text("Buat 48 profil")
        await { !model.busy && model.profiles.value.size == 50 }
        check(model.profiles.value.map { it.id }.toSet().size == 50)
        ui.onNodeWithTag("filter-Kerja").performScrollTo().performClick()
        ui.onNodeWithText("Profil B").assertDoesNotExist()
        ui.onNodeWithText("Tim 01").assertIsDisplayed()
        ui.onNodeWithTag("filter-Semua").performScrollTo().performClick()
        ui.onNodeWithTag("open-search").performClick()
        ui.onNodeWithTag("search").performTextReplacement("sekat.test")
        ui.onNodeWithText("Tim 01").assertIsDisplayed()
        ui.onNodeWithText("Tim 01").performTouchInput { longClick() }
        ui.onNodeWithText("1 dipilih").assertIsDisplayed()
        ui.onNodeWithText("Tim 01").assertIsOn()
        ui.onNodeWithTag("select-all").performClick()
        ui.onNodeWithText("48 dipilih").assertIsDisplayed()
        text("Sematkan")
        await { !model.busy && model.profiles.value.count { it.pinned } == 48 }
        icon("Tampilan kisi")
        await { model.grid.value }
        check(main { model.openTabs.isEmpty() })
    }

    @Test fun monitorJourney() {
        val a = profile(0)
        val b = profile(1)
        val ta = Tab(a.id)
        val tb = Tab(b.id)
        val first = load(a)
        val second = load(b)
        js(first, "window.alive = true")
        js(second, "document.body.style.backgroundColor = '#4852ad'")
        icon("Kembali ke profil")
        ui.onNodeWithTag("nav-Monitor").performClick()
        text("Pilih profil")
        ui.onNodeWithText("Tambahkan (0)").assertIsNotEnabled()
        text(a.name)
        text(b.name)
        text("Tambahkan (2)")
        await { model.monitorIds.size == 2 && model.previews.size == 2 }
        fun refreshed(tab: Tab, rgb: Int): Boolean {
            val frame = model.snapshot(tab) ?: return false
            val image = frame.pixels
            // A narrow thumbnail wraps the label across its centre. Sample the document margins.
            return frame.ticket == model.preview(tab)?.ticket && listOf(1, 2, 3, 4).all {
                image.getPixel(image.width / 20, image.height * it / 5) == rgb
            }
        }
        try {
            await { refreshed(ta, 0xff146d58.toInt()) && refreshed(tb, 0xff4852ad.toInt()) }
        } catch (_: ComposeTimeoutException) {
            error(main {
                "Monitor mismatch " + listOf(ta, tb).map { tab ->
                    val frame = model.snapshot(tab)
                    val preview = model.preview(tab)
                    "attached=${preview?.page?.session?.isAttachedToWindow} rendered=${frame != null} " +
                        "valid=${frame?.ticket == preview?.ticket} green=${refreshed(tab, 0xff146d58.toInt())} " +
                        "blue=${refreshed(tab, 0xff4852ad.toInt())}"
                }
            })
        }
        ui.waitForIdle()
        save("monitor", main { ui.activity.window.decorView.drawToBitmap() })
        val primary = ui.onNodeWithTag("monitor-${a.slot}").fetchSemanticsNode().boundsInWindow
        val secondary = ui.onNodeWithTag("monitor-${b.slot}").fetchSemanticsNode().boundsInWindow
        check(primary.width == secondary.width && primary.height > secondary.height)
        icon("Buka ${a.name} · ${a.groupName} di layar penuh")
        await { model.screen?.page?.session === first && model.screen?.fullscreen == true }
        check(js(first, "window.alive === true && window.touches === 0") == "true")
        icon("Kembali ke profil")
        await { model.monitoring && model.previews.size == 2 }
        ui.onNodeWithTag("preview-${b.id}").performClick()
        await { model.focusId == b.id }
        text("Tumpuk")
        await { model.mode == "stack" }
        text("Kisi")
        await { model.mode == "grid" }
        text("Jeda")
        await { model.paused && model.previews.isEmpty() }
        check(main { model.snapshot(ta) != null && model.snapshot(tb) != null })
        ui.onAllNodesWithText("sekat.test").assertCountEquals(2)
        text("Lanjutkan")
        await { !model.paused && refreshed(ta, 0xff146d58.toInt()) }
        ui.onNodeWithTag("preview-${a.id}").performClick()
        await { model.screen?.page?.session === first && model.screen?.fullscreen == true }
        check(js(first, "window.alive === true && window.touches === 0") == "true")
        icon("Kembali ke profil")
        await { model.monitoring && model.previews.size == 2 }
        icon("Monitor · ${b.name}")
        text("Keluarkan")
        await { !model.busy && model.monitorIds == setOf(a.id) }
        main { model.open(tb) }
        check(main { model.screen?.page?.session === second })
        storage(second, "B")
    }

    @Test fun devicePrivacy() {
        val secureLock = main {
            ui.activity.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
        }
        icon("Pengaturan")
        ui.onNodeWithText("Periksa perangkat").performScrollTo().performClick()
        ui.onNodeWithText("Privasi perangkat").assertIsDisplayed()
        for (label in listOf(
            "Sekat ${BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.RELEASE}",
            "WebView · ${checkNotNull(WebView.getCurrentWebViewPackage()).versionName}",
            "Profil terpisah didukung",
            if (secureLock) "Kunci layar tersedia" else "Kunci layar belum diatur",
            "Tangkapan layar diblokir",
            "Pencadangan aplikasi nonaktif",
            "Izin lokasi Android belum diberikan",
        )) ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        text("Selesai")
        ui.onNodeWithText("Privasi perangkat").assertDoesNotExist()
        if (!secureLock) {
            ui.onNodeWithText("Kunci aplikasi").performScrollTo().assertIsOff().performClick()
            ui.onNodeWithText("Kunci aplikasi").assertIsOff()
            check(!main { model.requiresUnlock })
        }
    }

    @Test fun appearanceAndPrivacy() {
        check(model.monitorIds == setOf(profile(0).id) && model.mode == "grid")
        check(main { ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0 })
        icon("Pengaturan")
        text("Gelap")
        await { model.theme == "dark" }
        text("English")
        await { model.theme == "dark" && english }
        icon("Close")
        ui.onAllNodesWithText("Profiles")[0].assertIsDisplayed()
        icon("Settings")
        text("Indonesia")
        await { !english }
        ui.onNodeWithText("Terang").assertIsDisplayed().performClick()
        await { model.theme == "light" && !english }
        ui.onNodeWithText("Kurangi gerakan").assertIsOff().performClick()
        await { model.reduced }
        ui.onNodeWithText("Kurangi gerakan").assertIsOn()
        ui.onNodeWithText("Kunci aplikasi").assertIsOff()
        icon("Tutup")
        val a = profile(0)
        val tab = Tab(a.id)
        load(a)
        await { model.snapshot(tab) != null }
        // Exercise lock invalidation only. No authentication success is injected.
        main { model.protect(a, true) }
        await { !model.busy && model.locked(profile(0)) }
        main {
            check(model.snapshot(tab) == null && tab !in model.openTabs)
            model.open(tab)
            check(model.screen == null)
        }
    }

    // Only the separate release-derived instrumentation job invokes these scenarios.
    private fun metric(line: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(2,
            Bundle().apply { putString("stream", "\nSEKAT_METRIC $line\n") })
    }

    @Test fun warmSwitches() {
        check(BuildConfig.BUILD_TYPE == "benchmark")
        val views = listOf(load(profile(0)), load(profile(1)))
        val window = ui.activity.window
        val durations = mutableListOf<Long>()
        var missed = 0
        var lost = 0
        val listener = Window.OnFrameMetricsAvailableListener { _, frame, dropped ->
            val ns = frame.getMetric(FrameMetrics.TOTAL_DURATION)
            val deadline = if (android.os.Build.VERSION.SDK_INT >= 31) frame.getMetric(FrameMetrics.DEADLINE)
                else 16_666_667L
            if (ns > 0) {
                durations += ns
                if (ns > deadline) missed++
            }
            lost += dropped
        }
        main { window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper())) }
        try {
            repeat(10) { round ->
                val slot = round % 2
                val expected = views[slot]
                val ready = CountDownLatch(1)
                val started = SystemClock.elapsedRealtimeNanos()
                main { model.open(Tab(profile(slot).id)) }
                await { model.screen?.page?.session === expected && expected.isAttachedToWindow }
                main {
                    expected.postVisualStateCallback(round.toLong(), object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) { ready.countDown() }
                    })
                }
                check(ready.await(10, TimeUnit.SECONDS))
                metric("warm_ms=" + (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000)
            }
            main {
                check(durations.isNotEmpty())
                metric("frames=${durations.size} missed_deadline=$missed callbacks_dropped=$lost")
            }
        } finally {
            main { window.removeOnFrameMetricsAvailableListener(listener) }
        }
    }

    private fun shellOutput(command: String): String {
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use { it.readText() }
    }

    @Test fun monitorLoad() {
        check(BuildConfig.BUILD_TYPE == "benchmark")
        val count = InstrumentationRegistry.getArguments().getString("pages")!!.toInt()
        check(count in setOf(1, 3, 5))
        if (model.profiles.value.size == 2) {
            main { check(model.save(null, ProfileDraft("CI", "chef", count = 3))) }
            await { model.profiles.value.size == 5 && !model.busy }
        }
        main { model.preference("monitor", "grid") }
        await { model.mode == "grid" }
        val members = model.profiles.value.take(count)
        for (member in members) {
            val view = load(member)
            js(view, "setInterval(()=>document.body.textContent=String(Date.now()), 350)")
        }
        main { model.addToMonitor(members.map { it.id }.toSet()) }
        await {
            model.previews.size == count && model.previews.all { (tab, display) ->
                model.snapshot(tab)?.ticket == display.ticket
            }
        }
        val initial = main { model.previews.keys.associateWith { model.snapshot(it)!!.capturedAt } }
        shellOutput("dumpsys batterystats --reset")
        val start = SystemClock.elapsedRealtime()
        // Let Compose render alongside the lifecycle-driven WebView sampling.
        ui.waitUntil(timeoutMillis = 35_000) { SystemClock.elapsedRealtime() - start >= 20_000 }
        val elapsed = SystemClock.elapsedRealtime() - start
        val oldestMs = main {
            val now = SystemClock.elapsedRealtime()
            initial.forEach { (tab, time) ->
                val frame = model.snapshot(tab)
                check(frame != null && frame.capturedAt > time && frame.liveFor(model.preview(tab)?.ticket,
                    now) > 0) {
                    "Stale preview n=$count active=${model.previews.size} updated=${frame != null && frame.capturedAt > time} " +
                        "age=${frame?.let { SystemClock.elapsedRealtime() - it.capturedAt }}"
                }
            }
            initial.keys.maxOf { now - checkNotNull(model.snapshot(it)).capturedAt }
        }
        metric("live_count=$count oldest_ms=$oldestMs")
        val uid = android.os.Process.myUid().toString()
        val estimate = shellOutput("dumpsys batterystats --checkin").lineSequence()
            .map { it.split(',') }.firstOrNull {
                it.size > 5 && it[1] == uid && it[3] == "pwi" && it[4] == "uid"
            }?.get(5)?.toDoubleOrNull()?.takeIf { it > 0 }
        fun rendererPids() = shellOutput("ps -A -o PID,NAME").lineSequence()
            .filter { "webview:sandboxed_process" in it }
            .mapNotNull { it.trim().substringBefore(' ').toIntOrNull() }.toSet()
        fun pss(pid: Int) = Regex("TOTAL PSS:\\s+(\\d+)").find(shellOutput("dumpsys meminfo $pid"))
            ?.groupValues?.get(1)?.toLong()?.takeIf { it > 0 }
        // A spare renderer may exit between ps and meminfo. Retry the entire sample,
        // never publish a partial sum or substitute zero for an unreadable process.
        for (attempt in 1..5) {
            val renderers = rendererPids()
            val appKb = pss(android.os.Process.myPid())
            val values = renderers.mapNotNull(::pss)
            if (appKb != null && values.isNotEmpty() && values.size == renderers.size && renderers == rendererPids()) {
                val rendererKb = values.sum()
                metric("pages=$count elapsed_ms=$elapsed app_kb=$appKb renderers=${renderers.size} " +
                    "renderer_kb=$rendererKb total_kb=${appKb + rendererKb} app_estimate_mah=${estimate ?: "NA"}")
                return
            }
            SystemClock.sleep(250)
        }
        error("No stable complete WebView PSS sample")
    }

    @Test fun restoreFifty() {
        await { model.grid.value }
        val all = model.profiles.value
        check(all.size == 50 && all.map { it.id }.distinct().size == 50)
        check(all.drop(2).all {
            it.pinned && it.groupName == "Kerja" && it.avatarKey == "astronaut" &&
                it.homepage == "https://sekat.test/start"
        })
        ui.onNodeWithTag("profiles").performScrollToIndex(47)
        ui.onNodeWithText("Tim 48").assertIsDisplayed()
        icon("Menu Tim 48")
        text("Edit profil")
        ui.onNodeWithTag("draft-name").performTextReplacement("Dibatalkan")
        icon("Batalkan perubahan")
        check(model.profiles.value == all && main { model.openTabs.isEmpty() })
        text("Tim 48")
        await { model.screen?.page?.tab?.profileId == profile(49).id }
        await { model.screen?.page?.session?.url == "https://sekat.test/start" }
        icon("Kembali ke profil")
        ui.onNodeWithText("Tim 48").assertIsDisplayed()
        check(main { model.openTabs.size == 1 })
    }

    @Test fun recreateActiveBrowser() {
        val owner = profile(1)
        val view = load(owner)
        check(js(view, "window.survivedRecreation = true") == "true")
        val before = main { ui.activity }
        ui.activityRule.scenario.recreate()
        ui.activityRule.scenario.onActivity { current ->
            check(before !== current)
            check(ViewModelProvider(current)[BrowserModel::class.java] === model)
            check(current.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
        await { model.screen?.page?.session === view && view.isAttachedToWindow }
        check(js(view, "window.survivedRecreation === true") == "true")
        check(main { model.locked(profile(0)) && model.openTabs == listOf(Tab(owner.id)) })
        storage(view, "B")
        icon("Kembali ke profil")
        ui.onNodeWithTag("profiles").performScrollToIndex(49)
        ui.onNodeWithText(owner.name).assertIsDisplayed()
    }

    @Test fun largeTextDashboard() {
        check(model.theme == "light" && model.reduced)
        check(main { ui.activity.resources.configuration.fontScale >= 1.99f })
        check(model.profiles.value.size == 50)
        val minimum = main { 48f * ui.activity.resources.displayMetrics.density }
        for (label in listOf("Pengaturan", "Tambah profil", "Tampilan daftar")) {
            val control = ui.onNodeWithContentDescription(label).assertIsDisplayed().assertHasClickAction()
            val bounds = control.fetchSemanticsNode().boundsInWindow
            check(bounds.width >= minimum - 1 && bounds.height >= minimum - 1) {
                "Small target: $label ${bounds.width}x${bounds.height} expected $minimum"
            }
        }
        ui.onNodeWithText("Tim 01").assertIsDisplayed()
        ui.onNodeWithTag("open-search").assertIsDisplayed().assertHasClickAction()
        ui.onNode(hasText("Tim 01") and hasText("Disematkan")).assertIsDisplayed()
        ui.waitForIdle()
        save("large-text", main { ui.activity.window.decorView.drawToBitmap() })
        ui.onNodeWithTag("profiles").performScrollToIndex(47)
        ui.onNodeWithText("Tim 48").assertIsDisplayed()
        icon("Pengaturan")
        ui.onNodeWithContentDescription("Tutup").assertIsDisplayed().performClick()
        check(main { model.openTabs.isEmpty() && model.locked(profile(0)) })
    }

    @Test fun replaceAndVerify() {
        val oldId = File(ui.activity.cacheDir, "retired-profile").readText()
        main {
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            check(oldId !in ProfileStore.getInstance().allProfileNames)
        }
        val fresh = profile(0)
        check(!fresh.pending && fresh.id != oldId && fresh.name == "A baru" && fresh.groupName == "Pribadi")
        val first = load(fresh)
        storage(first, null)
        worker(first, null)
        val second = load(profile(1))
        storage(second, "B")
        worker(second, "B")
    }

    @Test fun removeProfile() {
        main { check(model.save(null, ProfileDraft("Sementara", "chef"))) }
        await { !model.busy && model.profiles.value.size == 3 }
        val temporary = profile(2)
        icon("Menu Sementara")
        text("Hapus profil")
        text("Batal")
        check(profile(2) == temporary)
        icon("Menu Sementara")
        text("Hapus profil")
        text("Hapus profil")
        await { !model.busy && model.profiles.value.size == 2 }
        check(model.profiles.value.none { it.id == temporary.id })
        storage(load(profile(1)), "B")
    }

    @Test fun memoryPressure() {
        val a = profile(0)
        val b = profile(1)
        load(a)
        val second = load(b)
        main { model.showMonitor(true) }
        await { model.snapshot(Tab(a.id)) != null && model.previews.isNotEmpty() }
        main {
            model.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
            check(model.paused && model.previews.isEmpty() && model.openTabs.isEmpty())
            check(model.snapshot(Tab(a.id)) == null && model.snapshot(Tab(b.id)) == null)
            model.showMonitor(false)
        }
        val restored = load(b)
        check(restored !== second)
        storage(restored, "B")
    }

    @Test fun seedFiftyContexts() = inspectContexts(write = true)
    @Test fun verifyFiftyContexts() = inspectContexts(write = false)

    // Diagnostic only. Production creates profiles lazily on the first real navigation.
    @Test fun seedUnvisited() = inspectContexts(write = true, unvisited = true)
    @Test fun measureUnvisited() = inspectContexts(write = false, unvisited = true)

    private fun inspectContexts(write: Boolean, unvisited: Boolean = false) {
        val rows = if (unvisited) List(50) { slot ->
            val name = UUID.nameUUIDFromBytes("unvisited-$slot".toByteArray()).toString()
            Profile(name, slot, "probe", "chef")
        } else model.profiles.value
        check(rows.size == 50 && rows.none(model::locked))
        val engine = BrowserEngine()
        val context = ui.activity.applicationContext
        val target = "$origin/context-test/"
        val order = if (write) rows else rows.reversed()
        // Register real browsing contexts before the burst of HTTP cookie writes.
        // Do not add a grace period between the final flush and the process stop.
        if (write && !unvisited) inspectDocuments(order, write = true)
        val missing = if (!write) main {
            check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            val known = ProfileStore.getInstance().allProfileNames.toSet()
            rows.filter { it.id !in known }.toSet()
        } else emptySet()
        if (!unvisited) check(missing.isEmpty()) { "Profile registry missing ${missing.size} names before reopening" }
        var emptyStores = 0
        for (row in order) {
            if (row in missing) continue // Do not recreate a missing name on the diagnostic read.
            val view = main { engine.create(Tab(row.id), android.content.MutableContextWrapper(context)) }
            try {
                val cookies = main {
                    check(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
                    WebViewCompat.getProfile(view).cookieManager
                }
                val marker = "sekat_slot=${row.slot}"
                fun markers() = main {
                    cookies.getCookie(target).orEmpty().split(';').map { it.trim() }
                        .filter { it.startsWith("sekat_slot=") }
                }
                if (write) {
                    check(markers().isEmpty())
                    val saved = CompletableFuture<Boolean>()
                    main { cookies.setCookie(target, "$marker; Path=/context-test/; Secure; Max-Age=86400") { saved.complete(it) } }
                    check(saved.get(10, TimeUnit.SECONDS))
                    main { cookies.flush() }
                }
                val found = markers()
                if (unvisited && !write && found.isEmpty()) {
                    emptyStores++
                    continue
                }
                check(found.isNotEmpty()) { "Missing cookie at slot ${row.slot}" }
                check(found == listOf(marker)) { "Wrong or duplicate cookie at slot ${row.slot}" }
            } finally {
                main { view.destroy() }
            }
        }
        if (!write && unvisited) {
            metric("unvisited=50 missing_names=${missing.size} empty_stores=$emptyStores retained=${50 - missing.size - emptyStores}")
        } else if (!write) inspectDocuments(order, write = false)
        check(main { model.openTabs.isEmpty() })
    }

    private fun inspectDocuments(order: List<Profile>, write: Boolean) {
        // Visit one slot at a time, including the two original profiles. Keep B's existing data.
        for (row in order) {
            val view = load(row)
            check(main { model.openTabs == listOf(Tab(row.id)) })
            try {
                val key = if (row.slot == 1) "B" else "slot_${row.slot}"
                if (write && row.slot != 1) {
                    storage(view, null)
                    storage(view, key, write = true)
                } else {
                    storage(view, key)
                }
            } finally {
                main { model.release(Tab(row.id)) }
            }
        }
        check(main { model.openTabs.isEmpty() })
    }
}
