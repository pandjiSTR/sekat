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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import android.os.SystemClock
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import id.sekat.app.ui.SekatApp

class MainActivity : ComponentActivity() {
    private val model: BrowserModel by viewModels()
    private var prompt: CancellationSignal? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        setContent {
            SekatApp(model)
            if (model.ready) LaunchedEffect(Unit) {
                withFrameNanos { }
                reportFullyDrawn()
                if (BuildConfig.BUILD_TYPE == "benchmark") {
                    val elapsed = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
                    android.util.Log.i("SekatTiming", "ready_ms=$elapsed")
                }
            }
        }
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
