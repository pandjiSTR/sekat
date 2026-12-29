package id.sekat.app.ui

import id.sekat.app.tr
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import androidx.core.view.doOnLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import id.sekat.app.BrowserModel
import id.sekat.app.Display
import id.sekat.app.browser.Tab
import kotlinx.coroutines.delay
import id.sekat.app.browser.WebPage
import androidx.compose.ui.platform.LocalView

private class PageHost @JvmOverloads constructor(context: Context, private val interactive: Boolean = false) : FrameLayout(context) {
    init {
        isSaveFromParentEnabled = false
        if (!interactive) {
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }

    private var page: WebPage? = null

    fun show(next: WebPage?) {
        if (page === next) return
        page?.detach(this)
        page = next
        next?.attach(this, interactive)
    }

    override fun dispatchTouchEvent(event: MotionEvent) = interactive && super.dispatchTouchEvent(event)
    override fun dispatchGenericMotionEvent(event: MotionEvent) =
        interactive && super.dispatchGenericMotionEvent(event)
}

@Composable
fun Renderer(model: BrowserModel, display: Display, modifier: Modifier = Modifier) {
    key(display.fullscreen) {
        AndroidView(
            modifier = modifier,
            factory = { context -> PageHost(context, display.fullscreen) },
            update = { host -> host.show(display.page) },
            onReset = null,
            onRelease = { host -> host.show(null) },
        )
    }
    if (!display.ticket.tab.main) return
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, model, display) {
        val view = display.page.session
        val bounds = Rect()
        var waiting = false
        // WebView callbacks and frame expiry use Android time, independent of the
        // animation clock. Cancel immediately when the host or its ticket changes.
        val captureJob = owner.lifecycleScope.launch {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (!display.fullscreen && model.monitoring) {
                    delay((display.ticket.generation % model.liveLimit) * 900L / model.liveLimit)
                } else if (!model.reduced) delay(if (display.fullscreen) 400L else 300L)
                while (true) {
                    if (!waiting && view.getGlobalVisibleRect(bounds)) {
                        waiting = true
                        model.capture(display, view) { waiting = false }
                    }
                    delay(if (display.fullscreen) 2200L else 900L)
                }
            }
        }
        onDispose { captureJob.cancel() }
    }
}

@Composable
fun Preview(model: BrowserModel, tab: Tab, modifier: Modifier = Modifier,
    promote: Boolean = false, onPromote: () -> Unit = {}) {
    val display = model.preview(tab)
    val frame = model.snapshot(tab)
    // While the card grows, use its existing validated pixels without reparenting Chromium.
    var attach by remember(display, model.reduced) {
        mutableStateOf(frame == null || model.monitoring || model.reduced)
    }
    if (!attach && display != null) LaunchedEffect(display) {
        delay(EXPAND_MS.toLong())
        attach = true
    }
    DisposableEffect(tab) { onDispose { model.previewBounds.remove(tab) } }
    Box(modifier.onGloballyPositioned { model.previewBounds[tab] = it.boundsInRoot() }) {
        if (display != null && attach) Renderer(model, display, Modifier.matchParentSize())
        // This opaque sibling owns touch and accessibility. Only validated pixels are exposed.
        Box(
            Modifier.matchParentSize().background(MaterialTheme.colorScheme.surface)
                .testTag("preview-${tab.profileId}")
                .clickable(onClickLabel = if (promote) id.sekat.app.tr("Fokuskan profil", "Focus profile")
                    else tr("Buka layar penuh", "Open full screen")) { if (promote) onPromote() else model.open(tab) },
            contentAlignment = Alignment.Center,
        ) {
            when {
                frame != null -> Image(
                    frame.pixels.asImageBitmap(), tr("Pratinjau hanya-baca", "Read-only preview"),
                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                )
                display?.page?.failed == true -> Text(tr("Halaman gagal dimuat", "Page failed to load"))
                display?.page?.captureAllowed == false -> Text(tr("Pratinjau disembunyikan. Buka profil untuk melanjutkan.",
                    "Preview hidden. Open the profile to continue."))
                display == null -> Text(tr("Belum ada cuplikan", "No snapshot yet"))
                !display.page.loading -> Text(tr("Cuplikan belum tersedia. Ketuk untuk membuka situs.", "No preview yet. Tap to open the site."))
                else -> Text(tr("Menunggu tampilan situs…", "Waiting for the page…"))
            }
        }
    }
}

/** Only the original tab's validated in-memory frame can cover its live renderer. */
@Composable
fun PreviewTransition(model: BrowserModel, display: Display?) {
    val (tab, start) = model.transitionFrom ?: return
    val forward = display?.fullscreen == true
    var finished by remember(tab, forward) { mutableStateOf(false) }
    if (finished) return
    val frame = model.snapshot(tab)
    val usable = frame != null && !model.reduced && !start.isEmpty &&
        (if (forward) display?.ticket?.tab == tab else model.preview(tab) != null || tab in model.previewBounds)
    fun finish() {
        finished = true
        if (!forward && model.transitionFrom?.first == tab) model.transitionFrom = null
    }
    if (!usable || frame == null) {
        SideEffect { finish() }
        return
    }
    val root = LocalView.current
    // Only transform the already prepared image. The page and the list stay out of the animation loop.
    key(tab, forward, frame.ticket) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ImageView(context).apply {
                    isSaveFromParentEnabled = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(frame.pixels)
                    pivotX = 0f
                    pivotY = 0f
                    alpha = 0f
                    doOnLayout {
                        if (width == 0 || height == 0) {
                            finish()
                            return@doOnLayout
                        }
                        val origin = IntArray(2)
                        val host = IntArray(2)
                        root.getLocationInWindow(origin)
                        getLocationInWindow(host)
                        val dx = start.left + origin[0] - host[0]
                        val dy = start.top + origin[1] - host[1]
                        val sx = start.width / width
                        val sy = start.height / height
                        if (forward) {
                            translationX = dx
                            translationY = dy
                            scaleX = sx
                            scaleY = sy
                            alpha = 1f
                        }
                        animate().translationX(if (forward) 0f else dx).translationY(if (forward) 0f else dy)
                            .scaleX(if (forward) 1f else sx).scaleY(if (forward) 1f else sy)
                            .alpha(if (forward) 0f else 1f).setDuration(350L)
                            .withEndAction { finish() }.start()
                    }
                }
            },
            onReset = null,
            onRelease = {
                it.animate().cancel()
                it.setImageDrawable(null)
            },
        )
    }
}
