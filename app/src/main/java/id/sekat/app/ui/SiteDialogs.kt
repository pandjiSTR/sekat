package id.sekat.app.ui

import id.sekat.app.tr
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import id.sekat.app.browser.SiteRequests
import id.sekat.app.browser.SiteRequests.Action

@Composable
fun SiteDialogs(requests: SiteRequests, profile: String) {
    val request = requests.pending ?: return
    // Each picker has a unique ActivityResult key. Never forward a late result to a new tab.
    key(request.id) {
        val activity = LocalActivity.current
        val uploadOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            requests.answer(request, it != null, listOfNotNull(it))
        }
        val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            requests.answer(request, it.isNotEmpty(), it)
        }
        val download = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { requests.answer(request, it != null, listOfNotNull(it)) }
        val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            val granted = it
            if (!granted && requests.pending === request &&
                activity?.shouldShowRequestPermissionRationale(ACCESS_COARSE_LOCATION) == false) {
                requests.locationDenied()
            }
            requests.answer(request, granted)
        }
        if (!request.launched) {
            AlertDialog(
                onDismissRequest = { requests.answer(request, false) },
                title = { Text("$profile · ${request.site}") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(request.message)
                        if (request.action == Action.LOCATION &&
                            activity?.shouldShowRequestPermissionRationale(ACCESS_COARSE_LOCATION) == true) {
                            Text(tr("Android memerlukan izin lokasi untuk membagikannya ke situs ini. Anda tetap dapat menjelajah tanpa memberikan izin.", "Android needs location permission to share location with this site. You can still browse without granting it."))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { requests.answer(request, false) }) { Text(tr("Batal", "Cancel")) }
                },
                confirmButton = {
                    TextButton(onClick = {
                        request.launched = true
                        try {
                            when (request.action) {
                                Action.CONFIRM -> requests.answer(request, true)
                                Action.UPLOAD -> uploadOne.launch(arrayOf("*/*"))
                                Action.UPLOAD_MULTIPLE -> upload.launch(arrayOf("*/*"))
                                Action.DOWNLOAD -> download.launch("unduhan")
                                Action.LOCATION -> {
                                    if (requests.locationGranted()) requests.answer(request, true)
                                    else location.launch(ACCESS_COARSE_LOCATION)
                                }
                            }
                        } catch (_: android.content.ActivityNotFoundException) {
                            requests.answer(request, false)
                        }
                    }) { Text(if (request.action == Action.LOCATION) tr("Izinkan", "Allow") else tr("Lanjutkan", "Continue")) }
                },
            )
        }
    }
}
