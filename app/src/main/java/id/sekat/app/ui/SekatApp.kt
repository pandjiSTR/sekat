package id.sekat.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.sekat.app.BrowserModel
import id.sekat.app.browser.Tab
import id.sekat.app.data.Profile
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

private val light = lightColorScheme(
    primary = Color(0xFF4361EE), background = Color(0xFFF5F5F7),
    surface = Color.White, onBackground = Color(0xFF161618), onSurface = Color(0xFF161618),
)
private val dark = darkColorScheme(
    primary = Color(0xFF8296FF), background = Color(0xFF0D0D0F),
    surface = Color(0xFF19191C), onBackground = Color(0xFFF5F5F7), onSurface = Color(0xFFF5F5F7),
)
private const val EXPAND_MS = 280
private val cardShape = RoundedCornerShape(20.dp)
private val previewShape = RoundedCornerShape(12.dp)
private val typography = Typography().let { base ->
    Typography(
        headlineMedium = base.headlineMedium.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp),
    )
}

@Composable
fun SekatApp(model: BrowserModel) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = typography) {
        val rows by model.profiles.collectAsStateWithLifecycle()
        val state = rememberLazyGridState()
        val filters = remember { Filters() }
        val display = model.screen
        val profile = rows.find { it.id == display?.ticket?.tab?.profileId && !it.pending }
        val messages = remember { SnackbarHostState() }
        val message = model.message
        LaunchedEffect(message) {
            if (message != null) {
                messages.showSnackbar(message)
                if (model.message == message) model.message = null
            }
        }
        BackHandler(display != null || model.expanded != null) {
            if (display != null) model.back() else model.dashboard()
        }
        Scaffold(snackbarHost = { SnackbarHost(messages) }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (display != null && display.fullscreen && profile != null) {
                    Browser(model, display, profile, rows)
                    SiteDialogs(model.requests, profile.identity())
                } else {
                    Dashboard(model, rows, state, filters)
                }
                if (model.chooseTab) TabDialog(model, rows)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dashboard(model: BrowserModel, rows: List<Profile>, state: LazyGridState, filters: Filters) {
    val grid by model.grid.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val matches = remember(rows, filters.query, filters.group, filters.pinned) {
        rows.filter {
            it.matches(filters.query) && (filters.group == null || it.groupName == filters.group) &&
                (!filters.pinned || it.pinned)
        }.sortedByDescending { it.pinned }
    }
    fun top() {
        selection = emptySet()
        scope.launch { state.scrollToItem(0) }
    }
    fun reset() {
        filters.query = ""
        filters.pinned = false
        filters.group = null
        top()
    }
    fun toggle(id: String) {
        selection = if (id in selection) selection - id else selection + id
    }
    BackHandler(selection.isNotEmpty()) { selection = emptySet() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SekatLogo(background = MaterialTheme.colorScheme.background)
            Spacer(Modifier.width(8.dp))
            Text("sekat", Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            IconButton(onClick = model::toggleGrid) {
                val label = if (grid) "Tampilan daftar" else "Tampilan kisi"
                val ink = MaterialTheme.colorScheme.onBackground
                Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Profil", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Text("  ${matches.size}", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(filters.query, { filters.query = it; top() },
            Modifier.fillMaxWidth().testTag("search"), singleLine = true,
            placeholder = { Text("Cari nama, grup, atau domain") }, shape = RoundedCornerShape(16.dp),
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (filters.query.isNotEmpty()) IconButton(onClick = { filters.query = ""; top() }) {
                    Icon(Icons.Default.Close, "Bersihkan pencarian")
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = Color.Transparent,
            ))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupFilter("Semua", filters.group == null && !filters.pinned, ::reset)
            GroupFilter("Disematkan", filters.pinned) { filters.pinned = !filters.pinned; top() }
            rows.map { it.groupName }.distinct().filter { it.isNotEmpty() }.forEach { group ->
                GroupFilter(group, filters.group == group) {
                    filters.group = group.takeUnless { it == filters.group }
                    top()
                }
            }
        }
        if (!model.supported) Text("Perbarui Android System WebView untuk menggunakan profil terpisah.",
            color = MaterialTheme.colorScheme.error)
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!model.ready && !model.busy) Button(onClick = model::start) { Text("Coba muat profil lagi") }
        if (model.ready && matches.isEmpty()) {
            Text(if (rows.isEmpty()) "Buat profil pertama Anda." else "Tidak ada profil yang cocok.")
            if (rows.isNotEmpty()) TextButton(onClick = ::reset) { Text("Reset filter") }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (grid) 2 else 1),
            state = state, modifier = Modifier.weight(1f).fillMaxWidth().testTag("profiles"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            items(matches, key = { it.id }, span = { item ->
                GridItemSpan(if (item.id == model.expanded || item.pending) maxLineSpan else 1)
            }) { row ->
                ProfileCard(model, row, grid && row.id != model.expanded && !row.pending,
                    selection.isNotEmpty(), row.id in selection,
                    { toggle(row.id) }, { editing = row.id })
            }
        }
        Surface(Modifier.fillMaxWidth().padding(vertical = 10.dp), shape = RoundedCornerShape(32.dp),
            shadowElevation = 4.dp) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                if (selection.isEmpty()) {
                    TextButton(onClick = { top() }) { Text("Profil") }
                    FilledIconButton(onClick = { creating = true }, enabled = model.ready && !model.busy,
                        modifier = Modifier.size(52.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface)) {
                        Icon(Icons.Default.Add, "Tambah profil", Modifier.size(32.dp))
                    }
                    TextButton(enabled = matches.any { !it.pending }, onClick = {
                        selection = matches.filterNot { it.pending }.map { it.id }.toSet()
                    }) { Text("Pilih semua") }
                } else {
                    IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Default.Close, "Batal memilih") }
                    Text("${selection.size} dipilih")
                    val pin = rows.any { it.id in selection && !it.pinned }
                    TextButton(enabled = !model.busy, onClick = {
                        model.pin(selection, pin)
                        selection = emptySet()
                    }) { Text(if (pin) "Sematkan" else "Lepas pin") }
                }
            }
        }
    }
    val original = rows.find { it.id == editing }
    if (creating || original != null) ProfileEditor(model, rows, original, filters.group.orEmpty(),
        dismiss = { creating = false; editing = null },
        saved = { creating = false; editing = null; reset() })
}

private class Filters {
    var query by mutableStateOf("")
    var group by mutableStateOf<String?>(null)
    var pinned by mutableStateOf(false)
}

private fun Profile.identity() = if (groupName.isEmpty()) name else "$name · $groupName"

@Composable
private fun GroupFilter(label: String, selected: Boolean, choose: () -> Unit) {
    FilterChip(
        selected = selected, onClick = choose, label = { Text(label) },
        modifier = Modifier.testTag("filter-$label"),
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProfileCard(
    model: BrowserModel, profile: Profile, compact: Boolean, choosing: Boolean,
    chosen: Boolean, toggle: () -> Unit, edit: () -> Unit,
) {
    val tab = remember(profile.id) { Tab(profile.id) }
    val expanded = model.expanded == profile.id
    val pinned = profile.pinned
    val available = model.supported && !model.busy && !profile.pending
    var menu by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf(false) }

    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(EXPAND_MS), label = "chevron")
    Surface(shape = cardShape, shadowElevation = 1.dp,
        color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().animateContentSize(tween(EXPAND_MS)).padding(if (compact) 10.dp else 14.dp)) {
            val action = Modifier.combinedClickable(
                enabled = available, onClickLabel = if (choosing) "Pilih profil" else "Buka profil",
                onLongClickLabel = "Pilih beberapa profil", onLongClick = toggle,
                onClick = { if (choosing) toggle() else model.open(tab) },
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
            if (compact) Column(Modifier.fillMaxWidth().then(action)) { Identity() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                if (!compact) Row(Modifier.weight(1f).then(action), verticalAlignment = Alignment.CenterVertically) {
                    Identity()
                }
                if (choosing && !profile.pending) {
                    Checkbox(checked = chosen, onCheckedChange = { toggle() })
                } else if (!profile.pending) {
                    IconButton(onClick = { model.togglePreview(profile.id) }, enabled = available) {
                        Icon(Icons.Default.KeyboardArrowDown,
                            if (expanded) "Tutup pratinjau ${profile.name}" else "Lihat pratinjau ${profile.name}",
                            Modifier.graphicsLayer { rotationZ = angle })
                    }
                    Box {
                        IconButton(onClick = { menu = true }, enabled = available) {
                            Icon(Icons.Default.MoreVert, "Menu ${profile.name}")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit profil") }, onClick = {
                                menu = false
                                edit()
                            })
                            DropdownMenuItem(text = { Text(if (pinned) "Lepas pin" else "Pin sesi") },
                                onClick = { model.pin(setOf(profile.id), !pinned); menu = false })
                            if (tab in model.openTabs) {
                                DropdownMenuItem(text = { Text("Lepas sesi") },
                                    onClick = { menu = false; model.release(tab) })
                            }
                            DropdownMenuItem(text = { Text("Hapus data profil") },
                                onClick = { menu = false; erase = true })
                        }
                    }
                }
            }
            if (profile.pending) {
                val cleared = profile.id in model.cleared
                if (cleared) {
                    Text("Profil telah dihapus dari WebView. Pembersihan disk dapat berlanjut.")
                    TextButton(enabled = !model.busy, onClick = { model.discard(profile) }) {
                        Text("Hapus dari daftar")
                    }
                    OutlinedButton(onClick = { edit() }, enabled = !model.busy) {
                        Text("Buat profil pengganti")
                    }
                } else {
                    Text("Profil diblokir sampai penghapusan WebView berhasil.")
                    TextButton(onClick = model::retryCleanup, enabled = model.supported && !model.busy) { Text("Coba hapus lagi") }
                }
            } else if (expanded) {
                Spacer(Modifier.height(12.dp))
                Preview(model, tab, Modifier.fillMaxWidth().height(300.dp).clip(previewShape))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (model.screen?.ticket?.tab == tab) {
                        TextButton(onClick = { model.release(tab) }) { Text("Lepas sesi") }
                    } else {
                        TextButton(onClick = { model.open(tab, false) }) { Text("Muat") }
                    }
                    TextButton(onClick = { model.open(tab) }) { Text("Layar penuh") }
                }
            }
        }
    }

    if (erase) AlertDialog(
        onDismissRequest = { erase = false },
        title = { Text("Hapus data ${profile.identity()}?") },
        text = { Text("Semua tab profil ini akan ditutup. Data situs WebView profil ini akan dihapus dan profil lama tidak dapat dibuka lagi.") },
        confirmButton = {
            TextButton(onClick = { erase = false; model.erase(profile) }) { Text("Hapus data") }
        },
        dismissButton = { TextButton(onClick = { erase = false }) { Text("Batal") } },
    )

}

@Composable
private fun Status(model: BrowserModel, tab: Tab, pinned: Boolean, homepage: String) {
    val frame = model.snapshot(tab)
    val selected = model.screen?.takeIf { it.ticket.tab == tab }
    var fresh by remember(frame, selected) {
        mutableStateOf(frame != null && frame.liveFor(selected?.ticket, SystemClock.elapsedRealtime()) > 0)
    }
    LaunchedEffect(frame, selected) {
        if (frame != null && selected != null) {
            delay(frame.liveFor(selected.ticket, SystemClock.elapsedRealtime()))
            fresh = false
        }
    }
    val text = when {
        !model.supported -> "Tidak didukung"
        selected?.page?.failed == true -> "Gagal memuat"
        frame != null && selected != null && frame.ticket == selected.ticket &&
            selected.page.painted && fresh -> "Live"
        frame != null -> "Snapshot · " + remember(frame.at) {
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(frame.at))
        }
        selected != null -> if (selected.page.loading) "Memuat…" else "Menunggu cuplikan"
        tab in model.openTabs -> "Siaga"
        else -> origin(homepage)?.removePrefix("https://") ?: "Beranda"
    }
    Text(if (pinned) "$text · Pin" else text, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
