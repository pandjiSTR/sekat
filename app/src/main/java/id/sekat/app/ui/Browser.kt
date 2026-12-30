package id.sekat.app.ui

import id.sekat.app.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sekat.app.BrowserModel
import id.sekat.app.Display
import id.sekat.app.browser.HOME
import id.sekat.app.browser.origin
import id.sekat.app.browser.browserAddress
import id.sekat.app.browser.Tab
import id.sekat.app.data.Profile
import id.sekat.app.data.matches

@Composable
fun Browser(model: BrowserModel, display: Display, profile: Profile, rows: List<Profile>) {
    val page = display.page
    var switch by remember(display.ticket) { mutableStateOf(false) }
    var search by remember(display.ticket) { mutableStateOf("") }
    var address by remember(display.ticket) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Renderer(model, display, Modifier.fillMaxSize())
            if (page.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (page.failed) Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    Text(tr("Halaman tidak dapat dibuka", "Unable to open page"), style = MaterialTheme.typography.titleLarge)
                    Text(if (page.securityError) tr("Koneksi aman gagal. Periksa alamat situs dan waktu perangkat.", "Secure connection failed. Check the address and device time.")
                        else tr("Periksa koneksi dan alamat HTTPS.", "Check your connection and the HTTPS address."))
                    Button(onClick = { page.session.reload() }) { Text(tr("Coba lagi", "Retry")) }
                    TextButton(onClick = { model.navigate(HOME) }) { Text(tr("Buka Muse.ai", "Open Muse.ai")) }
                }
            }
        }
        Surface(tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 56.dp)
                            .clickable(onClickLabel = tr("Pindah profil", "Switch profile")) { switch = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatar(profile.avatarKey, Modifier.size(40.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (profile.groupName.isNotBlank()) Text(profile.groupName, maxLines = 1,
                                style = MaterialTheme.typography.labelSmall, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = { model.chooseTab = true }) {
                        Text(tr("Tab (${model.openTabs.count { it.profileId == profile.id }})", "Tabs (${model.openTabs.count { it.profileId == profile.id }})"))
                    }
                    IconButton(onClick = model::dashboard) { Icon(Icons.Default.Close, tr("Kembali ke profil", "Back to profiles")) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = model::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Kembali", "Back")) }
                    IconButton(onClick = { page.session.goForward() }, enabled = page.forward) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, tr("Maju", "Forward"))
                    }
                    Text(
                        page.site?.removePrefix("https://") ?: tr("Alamat HTTPS", "HTTPS address"),
                        Modifier.weight(1f).testTag("address-bar").clickable(onClickLabel = tr("Buka alamat", "Open address")) { address = true }
                            .padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    IconButton(onClick = { page.session.reload() }) {
                        Icon(Icons.Default.Refresh, tr("Muat ulang", "Reload"))
                    }
                }
            }
        }
    }
    if (address) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { address = false },
            title = { Text(tr("Buka alamat", "Open address")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    page.site?.let { Text(it) }
                    OutlinedTextField(
                        value = url, onValueChange = { url = it }, singleLine = true, modifier = Modifier.testTag("address-input"),
                        label = { Text(tr("Alamat HTTPS", "HTTPS address")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    TextButton(onClick = { address = false; model.navigate(profile.homepage) }) { Text(tr("Buka beranda profil", "Open profile homepage")) }
                    TextButton(onClick = { address = false; model.openTab(profile.id) }) { Text(tr("Tab baru di profil ini", "New tab in this profile")) }
                    val destination = if (url.isBlank()) page.site else origin(browserAddress(url))
                    if (destination == "https://muse.ai" || destination == "https://www.muse.ai") {
                        Text(tr("Masuk ke Muse.ai", "Sign in to Muse.ai"), style = MaterialTheme.typography.titleSmall)
                        Text(tr("Jika penyedia memblokir login di sini, pilih email atau nomor ponsel bila Muse.ai menawarkannya.",
                            "If your provider blocks sign-in here, choose email or phone if Muse.ai offers it."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { address = false; model.navigate(url) }, enabled = url.isNotBlank()) {
                    Text(tr("Buka", "Open"))
                }
            },
            dismissButton = { TextButton(onClick = { address = false }) { Text(tr("Batal", "Cancel")) } },
        )
    }
    if (switch) AlertDialog(
        onDismissRequest = { switch = false },
        title = { Text(tr("Pindah profil", "Switch profile")) },
        text = {
            Column {
                Text(tr("Simpan draf penting. Halaman dapat dimuat ulang jika memori menipis.", "Save important drafts. Pages may reload when memory is low."))
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(),
                    label = { Text(tr("Cari profil", "Search profiles")) }, singleLine = true)
                val candidates = rows.filter { !it.pending && it.matches(search) }.sortedByDescending { it.pinned }
                if (candidates.isEmpty()) Text(tr("Tidak ada profil yang cocok.", "No matching profiles."))
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(candidates, key = { it.id }) { target ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            switch = false
                            search = ""
                            model.open(Tab(target.id))
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatar(target.avatarKey)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(target.name)
                            if (target.groupName.isNotEmpty()) Text(target.groupName,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                }
            }
        },
        confirmButton = { TextButton(onClick = { switch = false }) { Text(tr("Tutup", "Close")) } },
    )
}

@Composable
fun TabDialog(model: BrowserModel, profiles: List<Profile>) {
    AlertDialog(
        onDismissRequest = { model.chooseTab = false },
        title = { Text(tr("Sesi dan tab aktif", "Active sessions and tabs")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Menutup tab atau melepas sesi dapat menghilangkan draf. Jika penuh, tutup satu tab lalu coba lagi.", "Closing a tab or releasing a session can discard a draft. If full, close a tab and try again."))
                model.openTabs.forEach { tab ->
                    val profile = profiles.find { it.id == tab.profileId && !it.pending } ?: return@forEach
                    val index = model.openTabs.takeWhile { it != tab }.count { !it.main && it.profileId == tab.profileId } + 1
                    val parent = model.hasChildren(tab)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatar(profile.avatarKey, Modifier.size(36.dp))
                        TextButton(onClick = { model.chooseTab = false; model.open(tab) }, modifier = Modifier.weight(1f)) {
                            Text(listOf(profile.name, profile.groupName,
                                if (tab.main) tr("Utama", "Main") else "Tab $index",
                                if (model.screen?.ticket?.tab == tab) tr("Aktif", "Active") else "",
                                if (parent) tr("Tutup tab anak dahulu", "Close child tabs first") else ""
                            ).filter { it.isNotEmpty() }.joinToString(" · "))
                        }
                        TextButton(enabled = !parent, onClick = { model.chooseTab = false; model.release(tab) }) {
                            Text(if (tab.main) tr("Lepas", "Release") else tr("Tutup", "Close"))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { model.chooseTab = false }) { Text(tr("Selesai", "Done")) } },
    )
}
