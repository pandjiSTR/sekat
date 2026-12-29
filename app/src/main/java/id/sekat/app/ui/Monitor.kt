package id.sekat.app.ui

import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sekat.app.*
import id.sekat.app.browser.Tab
import id.sekat.app.data.Profile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun Monitor(model: BrowserModel, rows: List<Profile>, settings: () -> Unit) {
    val members = remember(rows, model.monitorIds) {
        rows.filter { it.id in model.monitorIds && !it.pending }.sortedByDescending { it.pinned }
    }
    val focus = members.firstOrNull { it.id == model.focusId && !model.locked(it) }
        ?: members.firstOrNull { !model.locked(it) }
    val layout = model.mode
    val ordered = remember(members, focus, layout) {
        if (layout == "focus" && focus != null) listOf(focus) + (members - focus) else members
    }
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    val unlocked = members.filterNot(model::locked).map { it.id }
    val active = model.canRender && !model.busy && model.supported && !model.chooseTab
    LaunchedEffect(state, ordered, unlocked, active, focus, layout, model.openTabs) {
        if (!active) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged().collect { visible ->
                val candidates = visible.filter { it in unlocked }
                    .sortedByDescending { it == focus?.id }
                model.watchVisible(candidates)
            }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Monitor", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                MonitorCounts(model, members, active)
            }
            if (members.isNotEmpty()) TextButton(onClick = { model.pause(!model.paused) }) {
                Text(if (model.paused) tr("Lanjutkan", "Resume") else tr("Jeda", "Pause"))
            }
            SettingsButton(settings)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Keep the grid viewport stable when a pinned tab prevents another preview.
            if (active && model.monitorFull) {
                TextButton(onClick = { model.chooseTab = true }) {
                    Text(tr("Kapasitas penuh · Kelola tab", "At capacity · Manage tabs"))
                }
            }
            listOf("focus" to tr("Fokus", "Focus"), "stack" to tr("Tumpuk", "Stack"),
                "grid" to tr("Kisi", "Grid")).forEach { (key, label) ->
                GroupFilter(label, layout == key) {
                    model.preference("monitor", key)
                    scope.launch { state.scrollToItem(0) }
                }
            }
        }
        if (members.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(tr("Belum ada profil di Monitor.", "No profiles in Monitor yet."))
                Text(tr("Tekan lama kartu profil, lalu pilih Monitor.", "Hold a profile card, then select Monitor."))
                Button(onClick = { model.showMonitor(false) }) { Text(tr("Pilih profil", "Choose profiles")) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (layout == "stack") 1 else 2), state = state,
                modifier = Modifier.weight(1f).testTag("monitor-cards"),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(ordered, key = { it.id }, contentType = { "monitor" }, span = { item ->
                    GridItemSpan(if (layout == "focus" && item == focus) maxLineSpan else 1)
                }) { item ->
                    val large = layout == "focus" && item == focus
                    val tab = Tab(item.id)
                    var options by remember { mutableStateOf(false) }
                    val locked = model.locked(item)
                    Surface(shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp,
                        modifier = Modifier.testTag("monitor-${item.slot}")) {
                        Column(Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProfileAvatar(item.avatarKey, Modifier.size(if (large) 40.dp else 30.dp))
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleSmall)
                                    if (!locked) Status(model, tab, item.pinned, item.homepage)
                                }
                                if (large && !locked) IconAction(tr("Buka", "Open") + " " + item.name, { model.open(tab) }) {
                                    Icon(Icons.Default.ArrowForward, null)
                                }
                                Box {
                                    IconAction("Monitor · ${item.name}", { options = true }) {
                                        Icon(Icons.Default.MoreVert, null)
                                    }
                                    DropdownMenu(options, { options = false }) {
                                        if (!locked) {
                                            DropdownMenuItem(text = { Text(tr("Layar penuh", "Full screen")) },
                                                onClick = { options = false; model.open(tab) })
                                            DropdownMenuItem(text = {
                                                Text(if (item.pinned) tr("Lepas pin", "Unpin") else tr("Sematkan", "Pin"))
                                            }, onClick = { options = false; model.pin(setOf(item.id), !item.pinned) })
                                        }
                                        DropdownMenuItem(text = { Text(tr("Keluarkan", "Remove")) },
                                            onClick = { options = false; model.removeMonitor(item.id) })
                                    }
                                }
                            }
                            if (locked) {
                                TextButton(onClick = { activity.authenticate { model.authenticated(item.id) } }) {
                                    Text(tr("Buka kunci", "Unlock"))
                                }
                            } else {
                                Preview(model, tab, Modifier.fillMaxWidth()
                                    .height(if (large) 290.dp else if (layout == "stack") 215.dp else 138.dp)
                                    .clip(RoundedCornerShape(12.dp)), promote = layout == "focus" && !large) {
                                    model.focus(item.id)
                                    scope.launch { state.scrollToItem(0) }
                                }
                            }
                        }
                    }
                }
            }
        }
        TextButton(onClick = { model.showMonitor(false) }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Kembali ke profil", "Back to profiles"))
        }
    }
}

@Composable
private fun MonitorCounts(model: BrowserModel, members: List<Profile>, active: Boolean) {
    var tick by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    if (active) LaunchedEffect(Unit) {
        while (true) {
            tick = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    var live = 0
    var snapshots = 0
    for (member in members) {
        val tab = Tab(member.id)
        val frame = model.snapshot(tab) ?: continue
        if (frame.liveFor(model.preview(tab)?.ticket, maxOf(tick, frame.capturedAt)) > 0) live++
        else snapshots++
    }
    Text("$live Live · $snapshots Snapshot · ${members.size} " + tr("profil", "profiles"),
        style = MaterialTheme.typography.bodySmall)
}
