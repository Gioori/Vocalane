package io.github.vocalane.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vocalane.R
import androidx.compose.ui.res.stringResource
import io.github.vocalane.audio.AudioInput
import io.github.vocalane.audio.Phase
import io.github.vocalane.audio.Playback
import io.github.vocalane.audio.RecordingState
import io.github.vocalane.data.Consent
import io.github.vocalane.data.InputMode
import io.github.vocalane.data.Recording
import io.github.vocalane.data.Settings
import io.github.vocalane.sharing.ShareTarget
import io.github.vocalane.viewmodel.RecordingViewModel
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class Page { HOME, SETTINGS, ABOUT, VERSIONS, SMART_LOCK, LEGAL }

@Composable
fun VocalaneScreen(
    model: RecordingViewModel,
    microphoneGranted: Boolean,
    carStatus: String,
    notificationsGranted: Boolean,
    record: () -> Unit,
    stop: (Boolean) -> Unit,
    enableNotifications: () -> Unit,
    availableShares: () -> List<ShareTarget>,
    share: (ShareTarget) -> Unit,
    exit: () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val files by model.files.collectAsStateWithLifecycle()
    val inputs by model.inputs.collectAsStateWithLifecycle()
    val playback by model.player.state.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var legal by rememberSaveable { mutableStateOf(Legal.TERMS) }
    val accepted by Consent.accepted.collectAsStateWithLifecycle()
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    var shareOpen by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val activeFile = state.file
    val settingsLabel = stringResource(R.string.settings)

    if (!accepted) {
        WelcomePage(accept = Consent::accept, exit = exit)
        return
    }

    BackHandler(page != Page.HOME || archiveOpen || activeFile != null) {
        when {
            page == Page.SETTINGS -> page = Page.HOME
            page != Page.HOME -> page = Page.SETTINGS
            archiveOpen -> archiveOpen = false
            else -> model.closePreview()
        }
    }

    if (page == Page.SETTINGS) {
        SettingsPage(
            settings, inputs, notificationsGranted, enableNotifications,
            update = { model.updateSettings(it) },
            openArchive = { page = Page.HOME; archiveOpen = true },
            openAbout = { page = Page.ABOUT },
            openVersions = { page = Page.VERSIONS },
            openSmartLock = { page = Page.SMART_LOCK },
            openLegal = { legal = it; page = Page.LEGAL },
            eraseAll = { page = Page.HOME; archiveOpen = false; model.eraseAll() },
            back = { page = Page.HOME }
        )
        return
    }
    if (page == Page.ABOUT) {
        AboutPage(back = { page = Page.SETTINGS })
        return
    }
    if (page == Page.SMART_LOCK) {
        SmartLockPage(back = { page = Page.SETTINGS })
        return
    }
    if (page == Page.LEGAL) {
        LegalPage(legal, back = { page = Page.SETTINGS })
        return
    }
    if (page == Page.VERSIONS) {
        VersionsPage(back = { page = Page.SETTINGS })
        return
    }

    Scaffold { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppLogo(36)
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                        }
                        when {
                            archiveOpen || activeFile != null -> TextButton(onClick = {
                                when {
                                    archiveOpen -> archiveOpen = false
                                    else -> model.closePreview()
                                }
                            }) { Text(stringResource(R.string.back)) }
                            !state.busy -> IconButton(onClick = { page = Page.SETTINGS }) {
                                Text("⚙", style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.semantics { contentDescription = settingsLabel })
                            }
                        }
                    }
                    HorizontalDivider()
                }

                if (!archiveOpen && activeFile == null && !state.busy) {
                    item { CarSetupCard() }
                    item { FavoritesCard() }
                }

                val message = notice ?: state.message ?: playback.error
                if (message != null) item { Message(message) }

                when {
                    archiveOpen -> {
                        item { Heading(stringResource(R.string.recordings)) }
                        if (files.isEmpty()) item { Text(stringResource(R.string.no_recordings)) }
                        items(files, key = { it.file.name }) { entry ->
                            RecordingRow(entry, open = {
                                model.open(entry.file)
                                if (model.state.value.file == entry.file) archiveOpen = false
                            }, delete = { pendingDelete = entry.file.absolutePath })
                        }
                    }
                    state.phase == Phase.RECORDING || state.phase == Phase.PREPARING || state.phase == Phase.STOPPING ->
                        item { CaptureScreen(state, stop) }
                    activeFile != null -> item {
                        PreviewScreen(
                            state, playback,
                            saved = files.any { it.file == activeFile && it.saved },
                            play = { model.player.toggle(activeFile) },
                            seek = { model.player.seek(it) },
                            rerecord = record,
                            delete = { pendingDelete = activeFile.absolutePath },
                            keep = { model.keep(activeFile) },
                            share = { shareOpen = true }
                        )
                    }
                    else -> {
                        item { HomeScreen(settings, inputs, microphoneGranted, carStatus, record) }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.recent), style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = { archiveOpen = true }) { Text(stringResource(R.string.all)) }
                            }
                            if (files.isEmpty()) Text(stringResource(R.string.recordings_empty_hint))
                        }
                        items(files.take(3), key = { it.file.name }) { entry ->
                            RecordingRow(entry, { model.open(entry.file) }, { pendingDelete = entry.file.absolutePath })
                        }
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }

    val deletePath = pendingDelete
    if (deletePath != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    model.delete(File(deletePath))
                    pendingDelete = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    if (shareOpen && activeFile != null) {
        val targets = availableShares()
        AlertDialog(
            onDismissRequest = { shareOpen = false },
            title = { Text(stringResource(R.string.share_title)) },
            text = {
                Column {
                    if (targets.none { it != ShareTarget.CHOOSER }) {
                        Text(stringResource(R.string.share_no_whatsapp))
                    }
                    if (targets.isEmpty()) Text(stringResource(R.string.share_no_apps))
                    targets.forEach { target ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            onClick = { shareOpen = false; share(target) }
                        ) { Text(stringResource(target.label)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { shareOpen = false }) { Text(stringResource(R.string.close)) } }
        )
    }
}

@Composable
private fun HomeScreen(settings: Settings, inputs: List<AudioInput>, microphone: Boolean, carStatus: String, record: () -> Unit) {
    val bluetooth = inputs.filter { it.bluetooth }
    Panel {
        MicrophoneBadge(72)
        Heading(stringResource(R.string.record_heading))
        Text(stringResource(R.string.record_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Primary(stringResource(R.string.record), record)
        Text(stringResource(R.string.parked_hint), style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(14.dp))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (microphone) stringResource(R.string.mic_granted) else stringResource(R.string.mic_needed))
            Text(if (bluetooth.isEmpty()) stringResource(R.string.no_bt_input) else bluetooth.joinToString { it.name })
            Text(carStatus)
            Text(stringResource(R.string.preference, stringResource(settings.input.label)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CaptureScreen(state: RecordingState, stop: (Boolean) -> Unit) {
    val recording = state.phase == Phase.RECORDING
    val level by animateFloatAsState(state.amplitude, label = "Microphone level")
    val levelDescription = stringResource(R.string.mic_level)
    Panel {
        MicrophoneBadge(56)
        Heading(
            when (state.phase) {
                Phase.PREPARING -> stringResource(R.string.preparing_mic)
                Phase.STOPPING -> stringResource(R.string.saving)
                else -> stringResource(R.string.recording_now)
            }
        )
        Text(clock(state.elapsedMs), style = MaterialTheme.typography.displayLarge)
        Text(state.route ?: stringResource(R.string.input_unknown), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (recording) {
            LinearProgressIndicator(
                progress = { level },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { contentDescription = levelDescription }
            )
            Primary(stringResource(R.string.stop)) { stop(false) }
            TextButton(onClick = { stop(true) }) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun PreviewScreen(
    state: RecordingState,
    playback: Playback,
    saved: Boolean,
    play: () -> Unit,
    seek: (Long) -> Unit,
    rerecord: () -> Unit,
    delete: () -> Unit,
    keep: () -> Unit,
    share: () -> Unit
) {
    val positionDescription = stringResource(R.string.playback_position)
    Panel {
        MicrophoneBadge(56)
        Heading(stringResource(R.string.preview))
        Text(clock(state.elapsedMs), style = MaterialTheme.typography.displayMedium)
        Slider(
            value = (playback.positionMs / state.elapsedMs.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
            onValueChange = { seek((it * state.elapsedMs).toLong()) },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = positionDescription }
        )
        Text("${clock(playback.positionMs.toLong())} / ${clock(state.elapsedMs)}")
        OutlinedButton(onClick = play, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (playback.playing) stringResource(R.string.pause) else stringResource(R.string.play))
        }
        Primary(stringResource(R.string.share_whatsapp), share)
        if (!saved) {
            OutlinedButton(onClick = keep, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.keep)) }
        } else {
            Text(stringResource(R.string.kept_in_archive), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = rerecord) { Text(stringResource(R.string.rerecord)) }
            TextButton(onClick = delete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun RecordingRow(entry: Recording, open: () -> Unit, delete: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.forLanguageTag(stringResource(R.string.date_language))).format(Date(entry.createdMs)))
                Text(if (entry.saved) stringResource(R.string.saved) else stringResource(R.string.temporary), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = open) { Text(stringResource(R.string.open)) }
            TextButton(onClick = delete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun Panel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
internal fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
}

/** The launcher icon (wheel + sound wave) drawn in the header, so the app shows the same logo. */
@Composable
internal fun AppLogo(size: Int) {
    Surface(shape = CircleShape, color = colorResource(R.color.launcher_background)) {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
            // The adaptive-icon foreground is 108 units wide with the artwork in the middle 66.
            Image(
                painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                modifier = Modifier.requiredSize((size * 108f / 66f).dp)
            )
        }
    }
}

@Composable
private fun MicrophoneBadge(size: Int) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_microphone), contentDescription = null,
                modifier = Modifier.size((size / 2).dp),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer)
            )
        }
    }
}

@Composable
private fun Primary(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(label) }
}

@Composable
private fun Message(message: String) {
    Surface(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(message, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

internal fun clock(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
}
