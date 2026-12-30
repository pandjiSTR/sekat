package id.sekat.app.ui

import android.app.KeyguardManager
import android.content.pm.ApplicationInfo
import android.os.Build
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import id.sekat.app.*

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
internal val jakarta = FontFamily(
    *listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { weight -> Font(id.sekat.app.R.font.plus_jakarta_sans, weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))) }
        .toTypedArray()
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = jakarta, fontSize = size.sp, lineHeight = (size * 1.4).sp, fontWeight = weight)

val sekatTypography = Typography(
    headlineMedium = style(28, FontWeight.Bold), headlineSmall = style(22, FontWeight.Bold),
    titleLarge = style(20, FontWeight.Bold), titleMedium = style(16, FontWeight.SemiBold),
    titleSmall = style(14, FontWeight.Bold), bodyLarge = style(16), bodyMedium = style(14),
    bodySmall = style(12), labelLarge = style(14, FontWeight.SemiBold),
    labelMedium = style(12, FontWeight.Medium), labelSmall = style(12, FontWeight.Medium),
)

@Composable
fun Gate(model: BrowserModel) {
    val activity = LocalActivity.current as MainActivity
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        SekatLogo(background = MaterialTheme.colorScheme.background)
        Text(tr("Sekat terkunci", "Sekat is locked"), style = MaterialTheme.typography.headlineMedium)
        Button(onClick = { activity.authenticate { model.authenticated(null) } }) {
            Text(tr("Buka kunci", "Unlock"))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Settings(model: BrowserModel, dismiss: () -> Unit) {
    val activity = LocalActivity.current as MainActivity
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Pengaturan", "Settings"), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconAction(tr("Tutup", "Close"), dismiss) { Icon(Icons.Default.Close, null) }
            }
            Text(tr("Tampilan", "Appearance"), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("system" to tr("Sistem", "System"), "light" to tr("Terang", "Light"),
                    "dark" to tr("Gelap", "Dark")).forEach { (key, label) ->
                    GroupFilter(label, model.theme == key) { model.preference("theme", key) }
                }
            }
            Text(tr("Bahasa", "Language"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupFilter("Indonesia", !english) { model.preference("language", "id") }
                GroupFilter("English", english) { model.preference("language", "en") }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = model.reduced, role = Role.Switch,
                onValueChange = { model.preference("motion", if (it) "off" else "on") }),
                verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Kurangi gerakan", "Reduce motion"), Modifier.weight(1f))
                Switch(checked = model.reduced, onCheckedChange = null)
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = model.requiresUnlock, role = Role.Switch, enabled = !model.busy,
                onValueChange = { enable -> activity.authenticate { dismiss(); model.setAppProtection(enable) } }),
                verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Kunci aplikasi", "App lock"), Modifier.weight(1f))
                Switch(checked = model.requiresUnlock, enabled = !model.busy, onCheckedChange = null)
            }
            Text(tr("Gunakan biometrik atau kunci layar Android. Sesi yang dilindungi ditutup saat keluar dari aplikasi. Simpan draf terlebih dahulu.",
                "Use biometrics or your Android screen lock. Protected tabs close when you leave the app. Save drafts first."))
            if (model.requiresUnlock) OutlinedButton(onClick = { dismiss(); model.lockNow() }) {
                Text(tr("Kunci sekarang", "Lock now"))
            }
            HorizontalDivider()
            Text(tr("Privasi", "Privacy"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Data situs disimpan di WebView per profil. Preview disimpan di RAM. Situs yang dibuka menerima permintaan jaringan dan dapat meminta lokasi perkiraan. Sekat tidak memiliki layanan sinkronisasi.",
                "WebView keeps site data per profile. Previews stay in memory. Sites receive network requests and may request approximate location. Sekat has no sync service."))
            var checking by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { checking = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Periksa perangkat", "Check device"))
            }
            if (checking) DevicePrivacy(activity, model) { checking = false }
            Text("Plus Jakarta Sans · SIL OFL 1.1", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun DevicePrivacy(activity: MainActivity, model: BrowserModel, close: () -> Unit) {
    fun hasLock() = activity.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    var locked by remember { mutableStateOf(hasLock()) }
    var location by remember { mutableStateOf(model.requests.locationGranted()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locked = hasLock()
        location = model.requests.locationGranted()
    }
    val secure = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    val backup = activity.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0
    val version = remember { WebView.getCurrentWebViewPackage()?.versionName }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Privasi perangkat", "Device privacy")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Sekat ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE}")
                Text("WebView · " + (version ?: tr("Tidak tersedia", "Unavailable")))
                Text(when (model.engineSupport) {
                    true -> tr("Profil terpisah didukung", "Separate profiles supported")
                    false -> tr("Profil terpisah tidak didukung", "Separate profiles unsupported")
                    null -> tr("Memeriksa dukungan profil…", "Checking profile support…")
                })
                HorizontalDivider()
                Text(if (locked) tr("Kunci layar tersedia", "Screen lock set up")
                    else tr("Kunci layar belum diatur", "Screen lock not set up"))
                Text(if (secure) tr("Tangkapan layar diblokir", "Screen capture blocked")
                    else tr("Tangkapan layar diizinkan", "Screen capture allowed"))
                Text(if (backup) tr("Pencadangan aplikasi aktif", "App backup enabled")
                    else tr("Pencadangan aplikasi nonaktif", "App backup disabled"))
                Text(if (location) tr("Izin lokasi Android diberikan", "Android location permission granted")
                    else tr("Izin lokasi Android belum diberikan", "Android location permission not granted"))
                Text(tr("Situs tetap perlu izin lokasi di setiap profil. Pemeriksaan ini tidak mengakses lokasi.",
                    "Sites still need location permission in each profile. This check does not access your location."),
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(tr("Selesai", "Done")) } },
    )
}
