package id.sekat.app.ui

import id.sekat.app.tr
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
import id.sekat.app.data.defaultBatchSize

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
    val batchSize = defaultBatchSize(profiles.size)
    var count by rememberSaveable { mutableStateOf(batchSize.toString()) }
    var start by rememberSaveable { mutableStateOf("1") }
    val draft = ProfileDraft(name, draftKey, group, home,
        if (multiple) count.toIntOrNull()?.takeIf { it >= 2 } ?: 0 else 1,
        if (multiple) start.toIntOrNull() ?: 0 else 1)
    var nameEdited by rememberSaveable { mutableStateOf(false) }
    val errors = draft.errors(profiles, original)
    val nameError = errors.name.takeIf { nameEdited || name.isNotBlank() }
    val examples = if (multiple && name.isNotBlank()) draft.names() else emptyList()
    val title = when {
        original == null -> tr("Profil baru", "New profile")
        original.pending -> tr("Buat profil pengganti", "Create replacement profile")
        else -> tr("Edit profil", "Edit profile")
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
                    Icon(Icons.Default.Close, tr("Batalkan perubahan", "Discard changes"))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (original == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!multiple, { multiple = false }, { Text(tr("Satu", "Single")) })
                        FilterChip(multiple, { multiple = true }, { Text(tr("Banyak", "Multiple")) },
                            enabled = batchSize >= 2)
                    }
                    if (batchSize == 1) Text(tr("Tersisa satu slot profil.", "One profile slot left."),
                        style = MaterialTheme.typography.bodySmall)
                }
                AvatarSelector(selectedKey = draftKey, onSelect = { draftKey = it })
                OutlinedTextField(name, { name = it; nameEdited = true }, Modifier.fillMaxWidth().testTag("draft-name"),
                    isError = nameError != null,
                    singleLine = true, label = { Text(if (multiple) tr("Awalan nama", "Name prefix") else tr("Nama profil", "Profile name")) })
                FieldError(nameError)
                if (multiple) {
                    if (name.isBlank() && !nameEdited) Text(tr("Isi awalan nama untuk melihat contoh.",
                        "Enter a name prefix to see examples."), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(count, { count = it }, Modifier.weight(1f).testTag("draft-count"),
                            isError = errors.count != null,
                            singleLine = true, label = { Text(tr("Jumlah", "Count")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(start, { start = it }, Modifier.weight(1f).testTag("draft-start"),
                            isError = errors.first != null,
                            singleLine = true, label = { Text(tr("Nomor awal", "Start number")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    FieldError(errors.count)
                    FieldError(errors.first)
                    if (examples.isNotEmpty()) {
                        Text(tr("${examples.first()} sampai ${examples.last()}", "${examples.first()} to ${examples.last()}"))
                    }
                }
                OutlinedTextField(group, { group = it }, Modifier.fillMaxWidth().testTag("draft-group"),
                    isError = errors.group != null,
                    singleLine = true, label = { Text(tr("Grup (opsional)", "Group (optional)")) })
                FieldError(errors.group)
                val groups = profiles.map { it.groupName }.distinct().filter { it.isNotEmpty() }
                if (groups.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { label ->
                        FilterChip(group == label, { group = if (group == label) "" else label }, { Text(label) })
                    }
                }
                OutlinedTextField(home, { home = it }, Modifier.fillMaxWidth().testTag("draft-home"),
                    isError = errors.home != null,
                    singleLine = true, label = { Text(tr("Beranda HTTPS", "HTTPS homepage")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                FieldError(errors.home)
                if (original != null && !original.pending) Text(tr("Beranda digunakan saat membuka sesi baru.", "The homepage will open in new sessions."))
                if (original?.pending == true) Text(tr("Profil pengganti dimulai dengan data situs kosong.", "The replacement starts with no site data."))
            }
            FieldError(errors.form ?: errors.count.takeUnless { multiple })
            Button(
                onClick = { model.save(original, draft, saved) },
                enabled = model.ready && errors.message == null && !model.busy,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 52.dp),
            ) {
                Text(when {
                    original != null && !original.pending -> tr("Simpan", "Save")
                    multiple && errors.count == null -> tr("Buat ${draft.count} profil", "Create ${draft.count} profiles")
                    else -> tr("Buat profil", "Create profile")
                })
            }
        }
    }
}

@Composable
private fun FieldError(message: String?) {
    if (message != null) Text(message, color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall)
}
