package id.sekat.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import id.sekat.app.MainActivity
import id.sekat.app.tr
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import id.sekat.app.data.matches
import id.sekat.app.browser.origin
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.sekat.app.BrowserModel
import id.sekat.app.browser.Tab
import id.sekat.app.data.Profile
import id.sekat.app.data.Cleanup
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

private val light = lightColorScheme(
    primary = Color(0xFF4361EE), onPrimary = Color.White, background = Color(0xFFF5F5F7),
    surface = Color.White, onBackground = Color(0xFF161618), onSurface = Color(0xFF161618),
)
private val dark = darkColorScheme(
    primary = Color(0xFF8296FF), onPrimary = Color.Black, background = Color(0xFF0D0D0F),
    surface = Color(0xFF19191C), onBackground = Color(0xFFF5F5F7), onSurface = Color(0xFFF5F5F7),
)
internal const val EXPAND_MS = 280
private val cardShape = RoundedCornerShape(20.dp)
private val previewShape = RoundedCornerShape(12.dp)
@Composable
fun SekatApp(model: BrowserModel, readyFrame: () -> Unit) {
    val night = when (model.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (night) dark else light, typography = sekatTypography) {
        // Prepare the theme while stores open. No profile content before protection is known.
        if (!model.ready && model.busy) return@MaterialTheme
        var settings by remember { mutableStateOf(false) }
        if (model.appLocked && settings) SideEffect { settings = false }
        val rows by model.profiles
        val grid by model.grid
        val state = if (grid || rows.size > 4) rememberLazyGridState() else null
        val shortList = rememberScrollState()
        val filters = remember { Filters() }
        val display = model.screen
        val profile = rows.find { it.id == display?.ticket?.tab?.profileId && !it.pending }
        val messages = remember { SnackbarHostState() }
        val message = model.message
        if (message != null) {
            LaunchedEffect(message) {
                messages.showSnackbar(message)
                if (model.message == message) model.message = null
            }
        }
        BackHandler(!model.appLocked && (display != null || model.expanded != null || model.monitoring)) {
            if (display != null) model.back() else model.showMonitor(false)
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                if (model.ready) SideEffect(readyFrame)
                if (model.appLocked) {
                    Gate(model)
                    return@Box
                }
                if (display != null && display.fullscreen && profile != null && !model.locked(profile)) {
                    Browser(model, display, profile, rows.filterNot(model::locked))
                    SiteDialogs(model.requests, profile.identity())
                } else {
                    if (model.monitoring) Monitor(model, rows) { settings = true }
                    else Dashboard(model, rows, grid, state, shortList, filters) { settings = true }
                }
                if (settings) Settings(model) { settings = false }
                if (model.opening) AlertDialog(
                    onDismissRequest = model::cancelOpen,
                    text = { Text(tr("Memeriksa dukungan WebView…", "Checking WebView support…")) },
                    confirmButton = {
                        TextButton(onClick = model::cancelOpen) { Text(tr("Batal", "Cancel")) }
                    },
                )
                if (model.chooseTab) TabDialog(model, rows.filterNot(model::locked))
                PreviewTransition(model, display)
                if (message != null) SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dashboard(model: BrowserModel, rows: List<Profile>, grid: Boolean, state: LazyGridState?, shortList: ScrollState, filters: Filters, settings: () -> Unit) {
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val matches = remember(rows, filters.query, filters.group, filters.pinned) {
        rows.filter {
            it.matches(filters.query) && (filters.group == null || it.groupName == filters.group) &&
                (!filters.pinned || it.pinned)
        }.sortedByDescending { it.pinned }
    }
    val selection = if (picked.isEmpty()) picked else matches.filter {
        it.id in picked && !it.pending && !model.locked(it)
    }.map { it.id }.toSet()
    if (selection != picked) SideEffect { picked = selection }
    fun top() {
        picked = emptySet()
        scope.launch {
            if (state == null) shortList.scrollTo(0) else state.scrollToItem(0)
        }
    }
    fun reset() {
        filters.query = ""
        filters.pinned = false
        filters.group = null
        top()
    }
    fun toggle(id: String) {
        picked = if (id in selection) selection - id else selection + id
    }
    BackHandler(selection.isNotEmpty()) { picked = emptySet() }
    val twoColumns = grid && fitsTwoColumns()
    val stackActions = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width < (226.dp + 108.dp * fontScale).roundToPx()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Profil", "Profiles"), Modifier.weight(1f, fill = false).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium)
                Text("  ${matches.size}", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsButton(settings)
            GridButton(grid, model::toggleGrid)
        }
        Spacer(Modifier.height(10.dp))
        ProfileSearch(filters.query) { filters.query = it; top() }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupFilter(tr("Semua", "All"), filters.group == null && !filters.pinned, ::reset)
            GroupFilter(tr("Disematkan", "Pinned"), filters.pinned) { filters.pinned = !filters.pinned; top() }
            rows.map { it.groupName }.distinct().filter { it.isNotEmpty() }.forEach { group ->
                GroupFilter(group, filters.group == group) {
                    filters.group = group.takeUnless { it == filters.group }
                    top()
                }
            }
        }
        if (model.engineSupport == false) UnsupportedProfiles(model)
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!model.ready && !model.busy) Button(onClick = model::start) { Text(tr("Coba muat profil lagi", "Retry loading profiles")) }
        if (model.ready && matches.isEmpty()) {
            Text(if (rows.isEmpty()) tr("Buat profil pertama Anda.", "Create your first profile.") else tr("Tidak ada profil yang cocok.", "No matching profiles."))
            if (rows.isNotEmpty()) TextButton(onClick = ::reset) { Text(tr("Reset filter", "Reset filters")) }
        }
        if (state == null) {
            Column(Modifier.weight(1f).fillMaxWidth().testTag("profiles").verticalScroll(shortList)
                .padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in matches) key(row.id) {
                    ProfileCard(model, row, false, stackActions, selection.isNotEmpty(), row.id in selection,
                        { toggle(row.id) }, { editing = row.id })
                }
            }
        } else LazyVerticalGrid(
            columns = GridCells.Fixed(if (twoColumns) 2 else 1),
            state = state, modifier = Modifier.weight(1f).fillMaxWidth().testTag("profiles"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            items(matches, key = { it.id }, contentType = { "profile" }, span = { item ->
                GridItemSpan(if (item.id == model.expanded || item.pending) maxLineSpan else 1)
            }) { row ->
                ProfileCard(model, row, twoColumns && row.id != model.expanded && !row.pending, stackActions,
                    selection.isNotEmpty(), row.id in selection,
                    { toggle(row.id) }, { editing = row.id })
            }
        }
        Surface(Modifier.fillMaxWidth().padding(vertical = 10.dp), shape = RoundedCornerShape(20.dp)) {
            if (selection.isEmpty()) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Destination(tr("Profil", "Profiles"), true, ::top)
                    val addLabel = tr("Tambah profil", "Add profile")
                    val canAdd = model.ready && !model.busy
                    Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (canAdd) 1f else .38f))
                        .clickable(enabled = canAdd, role = Role.Button) { creating = true }
                        .semantics { contentDescription = addLabel }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.surface)
                    }
                    Destination("Monitor", false) { model.showMonitor(true) }
                }
            } else {
                Column {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { picked = emptySet() }) { Icon(Icons.Default.Close, tr("Batal memilih", "Cancel selection")) }
                    Text(tr("${selection.size} dipilih", "${selection.size} selected"),
                        Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    TextButton(modifier = Modifier.weight(1f).testTag("select-all"), onClick = {
                        picked = matches.filter { !it.pending && !model.locked(it) }.map { it.id }.toSet()
                    }) { Text(tr("Pilih semua", "Select all"), textAlign = TextAlign.Center) }
                  }
                  Row {
                    TextButton(modifier = Modifier.weight(1f), onClick = { model.addToMonitor(selection) },
                        enabled = !model.busy && model.engineSupport != false) { Text("Monitor") }
                    val pin = rows.any { it.id in selection && !it.pinned }
                    TextButton(modifier = Modifier.weight(1f), enabled = !model.busy, onClick = {
                        model.pin(selection, pin)
                        picked = emptySet()
                    }) { Text(if (pin) tr("Sematkan", "Pin") else tr("Lepas pin", "Unpin")) }
                  }
                }
            }
        }
    }
    val original = rows.find { it.id == editing }
    if (!model.appLocked && (creating || (original != null && !model.locked(original)))) ProfileEditor(model, rows, original, filters.group.orEmpty(),
        dismiss = { creating = false; editing = null },
        saved = { creating = false; editing = null; reset() })
}

@Composable
internal fun fitsTwoColumns(): Boolean {
    val width = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { width >= (52.dp + 320.dp * fontScale.coerceAtLeast(1f)).roundToPx() }
}

@Composable
internal fun UnsupportedProfiles(model: BrowserModel) {
    var checking by remember { mutableStateOf(false) }
    Text(tr("WebView di perangkat ini belum mendukung profil terpisah.",
        "WebView on this device doesn’t support separate profiles."), style = MaterialTheme.typography.bodyMedium)
    TextButton(onClick = { checking = true }) { Text(tr("Periksa perangkat", "Check device")) }
    if (checking) DevicePrivacy(LocalActivity.current as MainActivity, model) { checking = false }
}

@Composable
private fun RowScope.Destination(label: String, active: Boolean, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).heightIn(min = 52.dp).testTag("nav-$label").clip(previewShape)
        .selectable(active, role = Role.Tab, onClick = click),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            color = if (active) colors.primary else colors.onSurfaceVariant)
        Spacer(Modifier.padding(top = 4.dp).size(24.dp, 3.dp)
            .background(if (active) colors.primary else Color.Transparent, cardShape))
    }
}

@Composable
private fun ProfileSearch(query: String, change: (String) -> Unit) {
    var active by remember { mutableStateOf(false) }
    val label = tr("Cari nama, grup, atau domain", "Search name, group or domain")
    val shape = RoundedCornerShape(12.dp)
    if (active || query.isNotEmpty()) {
        val focus = remember { FocusRequester() }
        OutlinedTextField(query, change,
            Modifier.fillMaxWidth().testTag("search").focusRequester(focus)
                .onFocusChanged { if (it.isFocused) active = true },
            singleLine = true, placeholder = { Text(label) }, shape = shape,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                IconButton(onClick = { change(""); active = false }) {
                    Icon(Icons.Default.Close, tr("Bersihkan pencarian", "Clear search"))
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = Color.Transparent,
            ))
        if (active) LaunchedEffect(focus) { focus.requestFocus() }
    } else {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .testTag("open-search").clickable { active = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null)
            Spacer(Modifier.width(16.dp))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private class Filters {
    var query by mutableStateOf("")
    var group by mutableStateOf<String?>(null)
    var pinned by mutableStateOf(false)
}

internal fun Profile.identity() = if (groupName.isEmpty()) name else "$name · $groupName"

private class PreviewMotion(open: Boolean) {
    var fraction by mutableFloatStateOf(if (open) 1f else 0f)
    val visible by derivedStateOf { fraction > 0f }
    val settled by derivedStateOf { fraction >= 1f }
    var measuredHeight = 0
}

@Composable
internal fun GroupFilter(label: String, selected: Boolean, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pill = RoundedCornerShape(50)
    Box(Modifier.testTag("filter-$label").clip(pill)
        .selectable(selected, role = Role.Button, onClick = choose)
        .heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.surface else colors.onSurfaceVariant,
            modifier = Modifier.background(if (selected) colors.onSurface else Color.Transparent, pill)
                .padding(horizontal = 14.dp, vertical = 7.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProfileCard(
    model: BrowserModel, profile: Profile, compact: Boolean, stackActions: Boolean, choosing: Boolean,
    chosen: Boolean, toggle: () -> Unit, edit: () -> Unit,
) {
    val tab = remember(profile.id) { Tab(profile.id) }
    val expanded = model.expanded == profile.id
    val activity = LocalActivity.current as MainActivity
    val pinned = profile.pinned
    if (model.locked(profile) && !profile.pending) {
        Surface(shape = cardShape) {
            Column(Modifier.padding(16.dp)) {
                ProfileAvatar(profile.avatarKey)
                Text(profile.identity(), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { activity.authenticate { model.authenticated(profile.id) } }) {
                    Text(tr("Buka kunci", "Unlock"))
                }
            }
        }
        return
    }
    val available = model.engineSupport != false && !model.busy && !profile.pending
    var menu by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf<Cleanup?>(null) }

    val motion = remember(tab) { PreviewMotion(expanded) }
    Surface(shape = cardShape,
        color = if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 12.dp else 16.dp)) {
            val selecting = choosing && !profile.pending
            val action = if (selecting) Modifier.toggleable(
                value = chosen, enabled = available, role = Role.Checkbox, onValueChange = { toggle() }
            ) else Modifier.combinedClickable(
                enabled = available, onClickLabel = tr("Buka profil", "Open profile"),
                onLongClickLabel = tr("Pilih beberapa profil", "Select multiple profiles"), onLongClick = toggle,
                onClick = { model.open(tab) },
            )
            @Composable fun Identity() {
                ProfileAvatar(profile.avatarKey, Modifier.testTag("avatar-${profile.slot}"))
                Spacer(Modifier.size(10.dp))
                Column {
                    Text(profile.name, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (profile.groupName.isNotEmpty()) Text(profile.groupName,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!profile.pending) Status(model, tab, pinned, profile.homepage)
                }
            }
            val separate = stackActions && !compact && !choosing && !profile.pending && model.engineSupport != false
            if (separate) Row(Modifier.fillMaxWidth().then(action), verticalAlignment = Alignment.CenterVertically) {
                Identity()
            }
            if (compact) Column(Modifier.fillMaxWidth().then(action)) {
                Identity()
                if (selecting) Checkbox(checked = chosen, onCheckedChange = null)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (separate) Arrangement.End else Arrangement.SpaceEvenly) {
                if (!compact && !separate) Row(Modifier.weight(1f).then(action), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { Identity() }
                        Checkbox(checked = chosen, onCheckedChange = null)
                    } else Identity()
                }
                if (!choosing && !profile.pending && model.engineSupport != false) {
                    val previewLabel = if (expanded) tr("Tutup pratinjau ${profile.name}", "Close preview of ${profile.name}")
                        else tr("Lihat pratinjau ${profile.name}", "Preview ${profile.name}")
                    IconAction(previewLabel, { model.togglePreview(profile.id) }, available) {
                        Icon(Icons.Default.KeyboardArrowDown, null,
                            Modifier.graphicsLayer { rotationZ = 180f * motion.fraction })
                    }
                    Box {
                        IconAction(tr("Menu ${profile.name}", "Menu ${profile.name}"), { menu = true }, available) {
                            Icon(Icons.Default.MoreVert, null)
                        }
                        if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(tr("Pilih beberapa profil", "Select multiple profiles")) },
                                onClick = { menu = false; toggle() })
                            DropdownMenuItem(text = { Text(tr("Edit profil", "Edit profile")) }, onClick = {
                                menu = false
                                edit()
                            })
                            DropdownMenuItem(text = { Text(if (pinned) tr("Lepas pin", "Unpin") else tr("Pin sesi", "Pin session")) },
                                onClick = { model.pin(setOf(profile.id), !pinned); menu = false })
                            val joined = profile.id in model.monitorIds
                            DropdownMenuItem(text = { Text(if (joined) tr("Keluar dari Monitor", "Remove from Monitor")
                                else tr("Tambah ke Monitor", "Add to Monitor")) }, onClick = {
                                menu = false
                                if (joined) model.removeMonitor(profile.id) else model.addToMonitor(setOf(profile.id))
                            })
                            DropdownMenuItem(text = { Text(if (profile.protectedAccess)
                                tr("Nonaktifkan kunci", "Remove lock") else tr("Kunci profil", "Lock profile")) },
                                onClick = {
                                    menu = false
                                    activity.authenticate { model.protect(profile, !profile.protectedAccess) }
                                })
                            if (profile.protectedAccess) DropdownMenuItem(text = { Text(tr("Kunci sekarang", "Lock now")) },
                                onClick = { menu = false; model.lockNow() })
                            if (tab in model.openTabs) {
                                DropdownMenuItem(text = { Text(tr("Lepas sesi", "Release session")) },
                                    onClick = { menu = false; model.release(tab) })
                            }
                            DropdownMenuItem(enabled = model.supported, text = { Text(tr("Hapus data profil", "Clear profile data")) },
                                onClick = { menu = false; erase = Cleanup.RESET })
                            DropdownMenuItem(enabled = model.supported, text = {
                                Text(tr("Hapus profil", "Delete profile"), color = MaterialTheme.colorScheme.error)
                            }, onClick = { menu = false; erase = Cleanup.DELETE })
                        }
                    }
                }
            }
            if (profile.pending) {
                val cleared = profile.id in model.cleared
                if (cleared) {
                    Text(tr("Profil telah dihapus dari WebView. Pembersihan disk dapat berlanjut.", "Profile removed from WebView. Disk cleanup may continue."))
                    TextButton(enabled = !model.busy, onClick = { model.discard(profile) }) {
                        Text(tr("Hapus dari daftar", "Remove from list"))
                    }
                    OutlinedButton(onClick = { edit() }, enabled = !model.busy) {
                        Text(tr("Buat profil pengganti", "Create replacement profile"))
                    }
                } else {
                    Text(tr("Profil diblokir sampai penghapusan WebView berhasil.", "Profile blocked until WebView deletion succeeds."))
                    TextButton(onClick = model::retryCleanup, enabled = model.supported && !model.busy) { Text(tr("Coba hapus lagi", "Retry deletion")) }
                }
            } else if (expanded || motion.visible) {
                val reduced = model.reduced
                LaunchedEffect(motion, expanded, reduced) {
                    val end = if (expanded) 1f else 0f
                    if (reduced) motion.fraction = end
                    else if (motion.fraction != end) {
                        animate(motion.fraction, end, animationSpec = tween(EXPAND_MS)) { value, _ ->
                            motion.fraction = value
                        }
                    }
                }
                // Only measure the preview area during motion. On collapse keep its height,
                // never the protected pixels, input targets or WebView.
                Column(Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                    val child = measurable.measure(constraints)
                    if (expanded) motion.measuredHeight = child.height
                    val height = (motion.measuredHeight * motion.fraction).toInt()
                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                    layout(child.width, height) { if (expanded) child.placeWithLayer(0, 0) }
                }) {
                    if (expanded) {
                        Spacer(Modifier.height(12.dp))
                        Preview(model, tab, Modifier.fillMaxWidth().height(300.dp).clip(previewShape),
                            expanding = !reduced && !motion.settled)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (model.screen?.ticket?.tab == tab) {
                                TextButton(onClick = { model.release(tab) }) { Text(tr("Lepas sesi", "Release session")) }
                            } else {
                                TextButton(onClick = { model.open(tab, false) }) { Text(tr("Muat", "Load")) }
                            }
                            TextButton(onClick = { model.open(tab) }) { Text(tr("Layar penuh", "Full screen")) }
                        }
                    }
                }
            }
        }
    }

    erase?.let { action ->
        val delete = action == Cleanup.DELETE
        AlertDialog(
            onDismissRequest = { erase = null },
            title = { Text(if (delete) tr("Hapus profil ${profile.identity()}?", "Delete profile ${profile.identity()}?")
                else tr("Hapus data ${profile.identity()}?", "Clear data for ${profile.identity()}?")) },
            text = { Text(if (delete) tr("Profil, tab, data situs, dan entri Monitor akan dihapus permanen.",
                "The profile, tabs, site data and Monitor entry will be permanently deleted.")
                else tr("Tab ditutup, data situs dihapus, dan profil keluar dari Monitor. Nama, avatar, grup, beranda, pin, dan kunci tetap tersimpan.",
                    "Tabs close, site data is cleared and the profile leaves Monitor. Name, avatar, group, homepage, pin and lock are kept.")) },
            confirmButton = {
                TextButton(enabled = !model.busy, onClick = { erase = null; model.erase(profile, action) }) {
                    Text(if (delete) tr("Hapus profil", "Delete profile") else tr("Hapus data", "Clear data"))
                }
            },
            dismissButton = { TextButton(onClick = { erase = null }) { Text(tr("Batal", "Cancel")) } },
        )
    }

}

@Composable
internal fun Status(model: BrowserModel, tab: Tab, pinned: Boolean, homepage: String) {
    val frame = model.snapshot(tab)
    val selected = model.preview(tab)
    var fresh by remember(frame, selected) {
        mutableStateOf(frame != null && frame.liveFor(selected?.ticket, SystemClock.elapsedRealtime()) > 0)
    }
    if (frame != null && selected != null) {
        LaunchedEffect(frame, selected) {
            delay(frame.liveFor(selected.ticket, SystemClock.elapsedRealtime()))
            fresh = false
        }
    }
    val text = when {
        model.engineSupport == false -> null
        selected?.page?.failed == true -> tr("Gagal memuat", "Failed to load")
        selected?.page?.captureAllowed == false -> tr("Pratinjau disembunyikan", "Preview hidden")
        frame != null && selected != null && frame.ticket == selected.ticket &&
            selected.page.painted && fresh -> "Live"
        frame != null -> "Snapshot · " + remember(frame.at) {
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(frame.at))
        }
        selected != null -> if (selected.page.loading) tr("Memuat…", "Loading…") else tr("Menunggu cuplikan", "Waiting for snapshot")
        tab in model.openTabs -> tr("Siaga", "Standby")
        else -> null
    }
    val site = when {
        frame != null -> frame.site
        selected != null -> selected.page.site
        tab in model.openTabs -> model.sessionSite(tab)
        else -> remember(homepage) { origin(homepage) }
    }
    if (site != null) Text(site.removePrefix("https://"), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (text != null) Text(text, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (pinned) Text(tr("Disematkan", "Pinned"), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun SettingsButton(settings: () -> Unit) {
    IconAction(tr("Pengaturan", "Settings"), settings) {
        Icon(Icons.Default.Settings, null)
    }
}

@Composable
internal fun IconAction(label: String, action: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = action).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        if (enabled) content()
        else CompositionLocalProvider(LocalContentColor provides LocalContentColor.current.copy(alpha = .38f), content = content)
    }
}

@Composable
private fun GridButton(grid: Boolean, toggle: () -> Unit) {
    val label = if (grid) tr("Tampilan daftar", "List view") else tr("Tampilan kisi", "Grid view")
    IconAction(label, toggle) {
        val ink = MaterialTheme.colorScheme.onBackground
        Canvas(Modifier.size(22.dp)) {
            val step = size.width / 2
            for (r in 0..1) for (c in 0..1) {
                val w = if (grid) (if (c == 0) .22f else .66f) else .43f
                val x = if (grid && c == 1) .34f else c * .57f
                drawRoundRect(ink, Offset(size.width * x, r * step + step * .1f),
                    Size(size.width * w, step * .74f), CornerRadius(3f))
            }
        }
    }
}
