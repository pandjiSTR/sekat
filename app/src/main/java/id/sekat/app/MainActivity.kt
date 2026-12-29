package id.sekat.app

import android.os.Bundle
import android.os.Build
import android.os.CancellationSignal
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.os.SystemClock
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import coil3.SingletonImageLoader
import id.sekat.app.ui.SekatApp
import id.sekat.app.ui.jakarta

class MainActivity : ComponentActivity() {
    private val model: BrowserModel by viewModels()
    private var prompt: CancellationSignal? = null
    private val activityMs = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()

    @Suppress("DEPRECATION")
    fun authenticate(action: () -> Unit) {
        if (prompt != null || isFinishing || isDestroyed) return
        if (getSystemService(KeyguardManager::class.java)?.isDeviceSecure != true) {
            model.message = tr("Aktifkan kunci layar Android terlebih dahulu.", "Set up an Android screen lock first.")
            return
        }
        val signal = CancellationSignal()
        val builder = BiometricPrompt.Builder(this).setTitle(tr("Verifikasi Sekat", "Verify access to Sekat"))
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else builder.setDeviceCredentialAllowed(true)
        prompt = signal
        try {
            builder.build().authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (prompt !== signal || signal.isCanceled || isFinishing || isDestroyed) return
                    prompt = null
                    action()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (prompt !== signal) return
                    prompt = null
                    model.message = errString.toString()
                }
            })
        } catch (_: RuntimeException) {
            prompt = null
            model.message = tr("Verifikasi tidak tersedia.", "Authentication unavailable.")
        }
    }

    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val browser = model
        val app = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            // Both are process-wide, independent of any browser profile or screen lock.
            SingletonImageLoader.get(app)
            // Share the actual variable typeface cache used by Compose on the UI thread.
            try {
                createFontFamilyResolver(app).preload(jakarta)
            } catch (_: IllegalStateException) {
                // Best effort only. Compose still resolves fonts when the text is measured.
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        val decor = window.decorView
        decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                // Do not block the traversal that drives the first ready composition.
                if (!reported && browser.busy) return false
                decor.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent { SekatApp(browser, ::readyFrame) }
    }

    private var reported = false

    private fun readyFrame() {
        if (reported) return
        reported = true
        // Replace the launch background only when the opaque dashboard or lock is composed.
        window.setBackgroundDrawable(null)
        val composeMs = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        val decor = window.decorView
        val committed = Runnable {
            if (BuildConfig.BUILD_TYPE == "startup" || BuildConfig.BUILD_TYPE == "benchmark") {
                val elapsed = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
                val cpu = android.os.Process.getElapsedCpuTime()
                android.util.Log.i("SekatTiming", "activity_ms=$activityMs data_ms=${model.readyMs} compose_ms=$composeMs cpu_ms=$cpu ready_ms=$elapsed")
            }
            reportFullyDrawn()
            if (!isDestroyed) {
                model.checkEngine()
            }
        }
        if (decor.isHardwareAccelerated) decor.viewTreeObserver.registerFrameCommitCallback(committed)
        else decor.postOnAnimation(committed)
    }

    override fun onStart() {
        // ActivityResultRegistry may deliver the document picker result inside super.onStart().
        model.visibility(true)
        super.onStart()
    }

    override fun onStop() {
        model.visibility(false)
        super.onStop()
    }

    override fun onDestroy() {
        val running = prompt
        prompt = null
        running?.cancel()
        super.onDestroy()
    }
}
