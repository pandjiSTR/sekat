package id.sekat.app.ui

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
import id.sekat.app.*

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val jakarta = FontFamily(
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
            val version = remember { android.webkit.WebView.getCurrentWebViewPackage()?.versionName ?: "—" }
            Text("Android System WebView · $version", style = MaterialTheme.typography.bodySmall)
            Text("Plus Jakarta Sans · SIL OFL 1.1", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
        }
    }
}
