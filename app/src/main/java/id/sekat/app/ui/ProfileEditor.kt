package id.sekat.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.sekat.app.BrowserModel
import id.sekat.app.browser.HOME
import id.sekat.app.data.Profile
import id.sekat.app.data.ProfileDraft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditor(
    model: BrowserModel,
    profiles: List<Profile>,
    original: Profile?,
    initialGroup: String,
    dismiss: () -> Unit,
    saved: () -> Unit,
) {
    var multiple by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var draftKey by rememberSaveable { mutableStateOf(original?.avatarKey ?: CatAvatar.GLASSES.key) }
    var group by rememberSaveable { mutableStateOf(original?.groupName ?: initialGroup) }
    var home by rememberSaveable { mutableStateOf(original?.homepage ?: HOME) }
    var count by rememberSaveable { mutableStateOf("5") }
    var start by rememberSaveable { mutableStateOf("1") }
    val draft = ProfileDraft(name, draftKey, group, home,
        if (multiple) count.toIntOrNull()?.takeIf { it >= 2 } ?: 0 else 1,
        if (multiple) start.toIntOrNull() ?: 0 else 1)
    val invalid = draft.error(profiles, original)
    val title = when {
        original == null -> "Profil baru"
        original.pending -> "Buat profil pengganti"
        else -> "Edit profil"
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = dismiss, enabled = !model.busy) {
                    Icon(Icons.Default.Close, "Batalkan perubahan")
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (original == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!multiple, { multiple = false }, { Text("Satu") })
                        FilterChip(multiple, { multiple = true }, { Text("Banyak") })
                    }
                }
                AvatarSelector(selectedKey = draftKey, onSelect = { draftKey = it })
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("draft-name"),
                    singleLine = true, label = { Text(if (multiple) "Awalan nama" else "Nama profil") })
                if (multiple) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(count, { count = it }, Modifier.weight(1f).testTag("draft-count"),
                            singleLine = true, label = { Text("Jumlah") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(start, { start = it }, Modifier.weight(1f),
                            singleLine = true, label = { Text("Nomor awal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (name.isNotBlank() && draft.names().isNotEmpty()) {
                        Text("${draft.names().first()} sampai ${draft.names().last()}")
                    }
                }
                OutlinedTextField(group, { group = it }, Modifier.fillMaxWidth().testTag("draft-group"),
                    singleLine = true, label = { Text("Grup (opsional)") })
                val groups = profiles.map { it.groupName }.distinct().filter { it.isNotEmpty() }
                if (groups.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { label ->
                        FilterChip(group == label, { group = if (group == label) "" else label }, { Text(label) })
                    }
                }
                OutlinedTextField(home, { home = it }, Modifier.fillMaxWidth().testTag("draft-home"),
                    singleLine = true, label = { Text("Beranda HTTPS") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (original != null && !original.pending) Text("Beranda digunakan saat membuka sesi baru.")
                if (original?.pending == true) Text("Profil pengganti dimulai dengan data situs kosong.")
            }
            if (invalid != null && (name.isNotEmpty() || multiple)) {
                Text(invalid, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { model.save(original, draft, saved) },
                enabled = invalid == null && !model.busy,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 52.dp),
            ) {
                Text(when {
                    original != null && !original.pending -> "Simpan"
                    multiple -> "Buat ${draft.count} profil"
                    else -> "Buat profil"
                })
            }
        }
    }
}
