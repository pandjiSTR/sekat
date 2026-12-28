package id.sekat.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import id.sekat.app.browser.Tab
import org.junit.Test

/** No Compose test clock. Measure the real window with system animations enabled. */
class MotionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync { block() }

    private fun await(condition: () -> Boolean) {
        val start = SystemClock.elapsedRealtime()
        var done = false
        while (!done) {
            check(SystemClock.elapsedRealtime() - start < 20_000) { "Transition timed out" }
            SystemClock.sleep(20)
            main { done = condition() }
        }
    }

    private class Frames : Window.OnFrameMetricsAvailableListener {
        var count = 0
        var late = 0
        var dropped = 0
        var total = 0L
        var cpu = 0L
        var gpu = 0L
        var swap = 0L
        var gpuSamples = 0
        val uiCosts = mutableListOf<Long>()
        override fun onFrameMetricsAvailable(window: Window, frameMetrics: FrameMetrics, dropCountSinceLastInvocation: Int) {
            val ns = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (ns <= 0) return
            val deadline = if (android.os.Build.VERSION.SDK_INT >= 31) frameMetrics.getMetric(FrameMetrics.DEADLINE)
                else 16_666_667L
            count++
            if (ns > deadline) late++
            total += ns
            val ui = frameMetrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) +
                frameMetrics.getMetric(FrameMetrics.DRAW_DURATION) +
                frameMetrics.getMetric(FrameMetrics.ANIMATION_DURATION)
            cpu += ui
            uiCosts.add(ui)
            swap += frameMetrics.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val duration = frameMetrics.getMetric(FrameMetrics.GPU_DURATION)
                if (duration > 0) {
                    gpuSamples++
                    gpu += duration
                }
            }
            dropped += dropCountSinceLastInvocation
        }
    }

    private fun report(label: String, frames: Frames) {
        check(frames.count >= 20) { "No sustained motion for $label" }
        val p95 = frames.uiCosts.sorted()[(frames.count * 95 - 1) / 100]
        val gpu = if (frames.gpuSamples > 0) (frames.gpu / frames.gpuSamples / 1000).toString() else "NA"
        val result = "${label}_frames=${frames.count} late=${frames.late} dropped=${frames.dropped} " +
            "ui_p95_us=${p95 / 1000} gpu_us=$gpu swap_us=${frames.swap / frames.count / 1000} " +
            "avg_us=${frames.total / frames.count / 1000} ui_us=${frames.cpu / frames.count / 1000}"
        instrumentation.sendStatus(2, Bundle().apply { putString("stream", "\nSEKAT_METRIC $result\n") })
    }

    @Test fun transitions() {
        check(BuildConfig.BUILD_TYPE == "benchmark")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var model: BrowserModel
            lateinit var window: Window
            scenario.onActivity {
                model = ViewModelProvider(it)[BrowserModel::class.java]
                window = it.window
            }
            await { model.ready && model.supported && !model.busy }
            val tab = Tab(model.profiles.value.first().id)
            val url = "https://sekat.test/"
            main {
                check(!model.reduced)
                model.open(tab)
                val view = checkNotNull(model.screen).page.session
                view.stopLoading()
                view.loadDataWithBaseURL(url, "<html><body style='background:#146d58'>Motion</body></html>",
                    "text/html", "UTF-8", url)
            }
            await { model.snapshot(tab) != null }
            val expand = Frames()
            val full = Frames()
            val handler = Handler(Looper.getMainLooper())
            repeat(10) {
                main { model.dashboard() }
                SystemClock.sleep(550)
                main {
                    window.addOnFrameMetricsAvailableListener(expand, handler)
                    model.togglePreview(tab.profileId)
                }
                SystemClock.sleep(450)
                main { window.removeOnFrameMetricsAvailableListener(expand) }
                await { model.snapshot(tab)?.ticket == model.screen?.ticket && tab in model.previewBounds }
                main {
                    window.addOnFrameMetricsAvailableListener(full, handler)
                    model.open(tab)
                    check(model.transitionFrom?.first == tab)
                }
                SystemClock.sleep(500)
                main {
                    window.removeOnFrameMetricsAvailableListener(full)
                    check(model.screen?.fullscreen == true && model.screen?.page?.session?.isAttachedToWindow == true)
                }
            }
            report("expand", expand)
            report("full", full)
            // Separate calibration after the real journeys. Use the same secure window,
            // system animation scale and display, with no WebView or Compose work.
            val control = Frames()
            lateinit var bar: android.view.View
            scenario.onActivity { activity ->
                model.dashboard()
                model.release(tab)
                val panel = android.widget.FrameLayout(activity)
                panel.setBackgroundColor(android.graphics.Color.WHITE)
                bar = android.view.View(activity)
                bar.setBackgroundColor(android.graphics.Color.BLUE)
                panel.addView(bar, 96, 96)
                activity.setContentView(panel)
            }
            SystemClock.sleep(500)
            main { window.addOnFrameMetricsAvailableListener(control, handler) }
            repeat(10) { index ->
                main {
                    val end = if (index % 2 == 0) (window.decorView.width - bar.width).toFloat() else 0f
                    bar.animate().translationX(end).setDuration(350L).start()
                }
                SystemClock.sleep(500)
            }
            main { window.removeOnFrameMetricsAvailableListener(control) }
            report("control", control)
        }
    }
}
