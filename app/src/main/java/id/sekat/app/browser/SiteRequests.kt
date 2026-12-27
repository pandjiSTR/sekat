package id.sekat.app.browser

import id.sekat.app.tr
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.webkit.ValueCallback
import androidx.compose.runtime.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

/** A picker belongs to a single foreground document, even across Activity recreation. */
class SiteRequests(
    private val app: Context,
    private val scope: CoroutineScope,
    private val foreground: (WebPage) -> Boolean,
    private val notify: (String) -> Unit,
) {
    enum class Action { CONFIRM, LOCATION, UPLOAD, UPLOAD_MULTIPLE, DOWNLOAD }
    class Request(
        val page: WebPage,
        val action: Action,
        val message: String,
        val finish: (Boolean, List<Uri>) -> Unit,
    ) {
        val id = UUID.randomUUID().toString()
        val document = page.document
        val site = page.site
        var launched by mutableStateOf(false)
    }

    var pending by mutableStateOf<Request?>(null)
        private set
    private class Transfer(val page: WebPage, val job: Job)
    private var transfer: Transfer? = null

    private fun valid(request: Request) = request.site != null && foreground(request.page) &&
        request.page.site == request.site && request.page.document == request.document &&
        origin(request.page.session.url) == request.site

    private fun offer(request: Request) {
        if (pending == null && valid(request)) pending = request
        else request.finish(false, emptyList())
    }

    fun answer(request: Request, yes: Boolean, files: List<Uri> = emptyList()) {
        if (pending !== request) return
        pending = null
        request.finish(yes && valid(request), files)
    }

    fun cancel(page: WebPage? = null) {
        pending?.takeIf { page == null || it.page === page }?.let { answer(it, false) }
        transfer?.takeIf { page == null || it.page === page }?.job?.cancel()
    }

    fun cancelLocation(page: WebPage) {
        pending?.takeIf { it.page === page && it.action == Action.LOCATION }?.let { answer(it, false) }
    }

    suspend fun awaitCancellation(profileId: String) {
        transfer?.takeIf { it.page.tab.profileId == profileId }?.job?.cancelAndJoin()
    }

    fun locationGranted() = app.checkSelfPermission(ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun locationDenied() {
        notify(tr("Lokasi tidak dibagikan. Untuk mengaktifkannya, buka Pengaturan Android → Sekat → Izin.", "Location was not shared. To enable it, go to Android Settings → Sekat → Permissions."))
    }

    fun location(page: WebPage, respond: (Boolean) -> Unit) {
        offer(Request(page, Action.LOCATION, tr("Bagikan lokasi perkiraan ke situs ini untuk permintaan ini?", "Share approximate location with this site for this request?")) { yes, _ ->
            respond(yes && locationGranted())
        })
    }

    fun confirm(page: WebPage, message: String, respond: (Boolean) -> Unit) {
        offer(Request(page, Action.CONFIRM, message) { yes, _ -> respond(yes) })
    }

    private fun granted(uri: Uri, flags: Int): Boolean =
        uri.scheme == "content" && !uri.authority.isNullOrBlank() &&
            app.checkUriPermission(uri, Process.myPid(), Process.myUid(), flags) == PackageManager.PERMISSION_GRANTED

    fun upload(page: WebPage, multiple: Boolean, callback: ValueCallback<Array<Uri>>) {
        val action = if (multiple) Action.UPLOAD_MULTIPLE else Action.UPLOAD
        offer(Request(page, action, tr("Pilih berkas untuk dikirim ke situs ini?", "Choose files to send to this site?")) { yes, files ->
            val authorized = yes && files.isNotEmpty() && (multiple || files.size == 1) &&
                files.all { granted(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            callback.onReceiveValue(if (authorized) files.toTypedArray() else null)
        })
    }

    fun download(page: WebPage, address: String) {
        val source = origin(address) ?: return notify(tr("Unduhan ini tidak menyediakan tautan HTTPS langsung.", "This download has no direct HTTPS link."))
        if (transfer?.job?.isCompleted == false) return notify(tr("Tunggu unduhan sebelumnya selesai.", "Wait for the previous download to finish."))
        offer(Request(page, Action.DOWNLOAD, tr("Simpan unduhan dari $source? Tetap di tab ini selama mengunduh.", "Save the download from $source? Stay on this tab until it finishes.")) { yes, files ->
            val uri = files.singleOrNull()
            if (yes && uri != null && granted(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) {
                startDownload(page, address, uri)
            }
        })
    }

    private fun startDownload(page: WebPage, address: String, uri: Uri) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                // Never attach a profile cookie to a cross-origin URL or follow a redirect with it.
                val cookie = if (page.site == origin(address) &&
                    WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    val profile = WebViewCompat.getProfile(page.session)
                    check(profile.name == page.tab.contextId)
                    profile.cookieManager.getCookie(address)
                } else null
                withContext(Dispatchers.IO) {
                    val connection = URL(address).openConnection() as HttpsURLConnection
                    try {
                        connection.connectTimeout = 15_000
                        connection.readTimeout = 30_000
                        connection.instanceFollowRedirects = false
                        connection.useCaches = false
                        if (!cookie.isNullOrEmpty()) connection.setRequestProperty("Cookie", cookie)
                        check(connection.responseCode == 200)
                        ensureActive()
                        connection.inputStream.use { input ->
                            requireNotNull(app.contentResolver.openOutputStream(uri, "w")).use { output ->
                                val buffer = ByteArray(32768)
                                while (true) {
                                    val size = input.read(buffer)
                                    if (size < 0) break
                                    ensureActive()
                                    output.write(buffer, 0, size)
                                }
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                notify(tr("Unduhan tersimpan.", "Download saved."))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notify(tr("Unduhan gagal. Gunakan tautan HTTPS langsung dan periksa tujuan.", "Download failed. Use a direct HTTPS link and check the destination."))
            }
        }
        transfer = Transfer(page, job)
        job.invokeOnCompletion { scope.launch { if (transfer?.job === job) transfer = null } }
        job.start()
    }
}
