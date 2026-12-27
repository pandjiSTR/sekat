package id.sekat.app.ui

import id.sekat.app.tr
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import id.sekat.app.BrowserModel
import id.sekat.app.Display
import id.sekat.app.browser.Tab
import kotlinx.coroutines.delay
import android.webkit.WebView

private class PageHost @JvmOverloads constructor(context: Context, private val interactive: Boolean = false) : FrameLayout(context) {
    init {
        isSaveFromParentEnabled = false
        if (!interactive) {
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent) = interactive && super.dispatchTouchEvent(event)
    override fun dispatchGenericMotionEvent(event: MotionEvent) =
        interactive && super.dispatchGenericMotionEvent(event)
}

@Composable
fun Renderer(model: BrowserModel, display: Display, modifier: Modifier = Modifier) {
    key(display.ticket) {
        var target by remember { mutableStateOf<WebView?>(null) }
        AndroidView(
            modifier = modifier,
            factory = { context ->
                PageHost(context, display.fullscreen).also {
                    display.page.attach(it, display.fullscreen)
                    target = display.page.session
                }
            },
            onReset = null,
            onRelease = { host ->
                target = null
                display.page.detach(host)
            },
        )
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(target, owner, model, display) {
            if (!display.ticket.tab.main) return@LaunchedEffect
            val view = target ?: return@LaunchedEffect
            val bounds = Rect()
            var waiting = false
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    if (!waiting && view.getGlobalVisibleRect(bounds)) {
                        waiting = true
                        model.capture(display, view) { waiting = false }
                    }
                    delay(if (display.fullscreen) 2200L else 900L)
                }
            }
        }
    }
}

@Composable
fun Preview(model: BrowserModel, tab: Tab, modifier: Modifier = Modifier,
    promote: Boolean = false, onPromote: () -> Unit = {}) {
    val display = model.preview(tab)
    val frame = model.snapshot(tab)
    DisposableEffect(tab) { onDispose { model.previewBounds.remove(tab) } }
    Box(modifier.onGloballyPositioned { model.previewBounds[tab] = it.boundsInRoot() }) {
        if (display != null) Renderer(model, display, Modifier.matchParentSize())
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
    val frame = model.snapshot(tab)
    var container by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val progress = remember(tab, forward) { Animatable(if (forward) 0f else 1f) }
    LaunchedEffect(tab, forward, container) {
        if (container == null) return@LaunchedEffect
        if (!model.reduced && frame != null) progress.animateTo(if (forward) 1f else 0f, tween(350))
        if (!forward) model.transitionFrom = null
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { container = it.boundsInRoot() }) {
        val end = container ?: return@Box
        if (frame == null || model.reduced || end.isEmpty || start.isEmpty ||
            (forward && display?.ticket?.tab != tab) ||
            (!forward && model.preview(tab) == null && tab !in model.previewBounds)) return@Box
        Image(frame.pixels.asImageBitmap(), null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = progress.value
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = t + (1f - t) * start.width / end.width
                scaleY = t + (1f - t) * start.height / end.height
                translationX = (start.left - end.left) * (1f - t)
                translationY = (start.top - end.top) * (1f - t)
                alpha = (1f - t).times(4f).coerceIn(0f, 1f)
            }.background(MaterialTheme.colorScheme.surface))
    }
}
