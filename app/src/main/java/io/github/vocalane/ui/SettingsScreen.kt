package io.github.vocalane.ui

import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.vocalane.BuildConfig
import io.github.vocalane.R
import io.github.vocalane.audio.AudioInput
import io.github.vocalane.data.InputMode
import io.github.vocalane.data.Quality
import io.github.vocalane.data.Settings
import io.github.vocalane.data.ThemeMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Full-screen settings page, opened from the gear in the home header. */
@Composable
internal fun SettingsPage(
    settings: Settings,
    inputs: List<AudioInput>,
    notificationsGranted: Boolean,
    enableNotifications: () -> Unit,
    update: ((Settings) -> Settings) -> Unit,
    openArchive: () -> Unit,
    openAbout: () -> Unit,
    openVersions: () -> Unit,
    openSmartLock: () -> Unit,
    openLegal: (Legal) -> Unit,
    eraseAll: () -> Unit,
    back: () -> Unit
) {
    var erasing by rememberSaveable { mutableStateOf(false) }
    if (erasing) {
        AlertDialog(
            onDismissRequest = { erasing = false },
            title = { Text(stringResource(R.string.erase_title)) },
            text = { Text(stringResource(R.string.erase_text)) },
            confirmButton = {
                TextButton(onClick = { erasing = false; eraseAll() }) { Text(stringResource(R.string.erase_confirm)) }
            },
            dismissButton = { TextButton(onClick = { erasing = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    var feedback by rememberSaveable { mutableStateOf(false) }
    if (feedback) FeedbackDialog { feedback = false }
    Page(stringResource(R.string.settings), back) {
        CarSetupCard(alwaysExpanded = true)
        Section(stringResource(R.string.section_recording)) {
            Options(stringResource(R.string.quality), Quality.entries, settings.quality, { it.label }) { selected ->
                update { it.copy(quality = selected) }
            }
            HorizontalDivider()
            Options(stringResource(R.string.preferred_input), InputMode.entries, settings.input, { it.label }) { selected ->
                update { it.copy(input = selected) }
            }
            if (!notificationsGranted) {
                TextButton(onClick = enableNotifications) { Text(stringResource(R.string.enable_rec_notif)) }
            }
        }
        Section(stringResource(R.string.section_appearance)) {
            Options(stringResource(R.string.theme), ThemeMode.entries, settings.theme, { it.label }) { selected ->
                update { it.copy(theme = selected) }
            }
        }
        Section(stringResource(R.string.section_archive)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.cleanup))
                    Text(
                        stringResource(R.string.cleanup_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = settings.cleanup, onCheckedChange = { checked -> update { it.copy(cleanup = checked) } })
            }
            TextButton(onClick = openArchive) { Text(stringResource(R.string.manage_recordings)) }
        }
        Section(stringResource(R.string.audio_diag)) {
            if (inputs.isEmpty()) Text(stringResource(R.string.no_inputs))
            inputs.forEach { Text("• ${it.name}", style = MaterialTheme.typography.bodyMedium) }
            Text(
                stringResource(R.string.input_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Section(stringResource(R.string.section_privacy)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.online_speech))
                    Text(
                        stringResource(R.string.online_speech_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = settings.onlineSpeech, onCheckedChange = { on -> update { it.copy(onlineSpeech = on) } })
            }
            HorizontalDivider()
            Legal.entries.forEach { legal -> TextButton(onClick = { openLegal(legal) }) { Text(stringResource(legal.title)) } }
            HorizontalDivider()
            TextButton(onClick = { erasing = true }) {
                Text(stringResource(R.string.erase_all), color = MaterialTheme.colorScheme.error)
            }
        }
        LinkCard(R.drawable.ic_lock_wave, R.string.lock_title, R.string.lock_entry_detail, openSmartLock)
        LinkCard(R.drawable.ic_feedback, R.string.feedback_title, R.string.feedback_detail) { feedback = true }
        LinkCard(R.drawable.ic_history, R.string.versions_title, R.string.versions_entry_detail, openVersions)
        LinkCard(R.drawable.ic_about, R.string.about_entry, R.string.about_entry_detail, openAbout)
    }
}

@Composable
private fun LinkCard(@DrawableRes icon: Int, @StringRes title: Int, @StringRes detail: Int, open: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = open),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = colorResource(R.color.launcher_background)) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(26.dp))
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What each version brought, newest first. */
@Composable
internal fun VersionsPage(back: () -> Unit) {
    Page(stringResource(R.string.versions_title), back) {
        VersionHistory.releases.forEach { ReleaseCard(it) }
    }
}

@Composable
private fun ReleaseCard(release: Release) {
    val colors = MaterialTheme.colorScheme
    val locale = Locale.forLanguageTag(stringResource(R.string.date_language))
    val date = LocalDate.parse(release.date).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${stringResource(R.string.app_name)} ${release.version}",
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.primary
                )
                if (release.version == BuildConfig.VERSION_NAME) StatusPill(stringResource(R.string.versions_installed), true)
            }
            Text(date, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(stringResource(release.summary), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            ReleaseList(R.string.versions_new, release.news)
            ReleaseList(R.string.versions_fixes, release.fixes)
        }
    }
}

@Composable
private fun ReleaseList(@StringRes title: Int, @ArrayRes lines: Int) {
    if (lines == 0) return
    Text(stringResource(title), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
    stringArrayResource(lines).forEach { Bullet(it) }
}

/** App card: logo, version, privacy notice, permissions and safe-driving note. */
@Composable
internal fun AboutPage(back: () -> Unit) {
    Page(stringResource(R.string.about_title), back) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppLogo(96)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }
        Section(stringResource(R.string.privacy_title)) {
            Bullets(R.string.privacy_local, R.string.privacy_notifications, R.string.privacy_accessibility,
                R.string.privacy_microphone)
        }
        Section(stringResource(R.string.permissions_title)) {
            Bullets(R.string.perm_mic, R.string.perm_notif, R.string.perm_a11y, R.string.perm_battery, R.string.perm_contacts)
        }
        Section(stringResource(R.string.driving_title)) {
            Text(stringResource(R.string.driving_text), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            stringResource(R.string.disclaimer),
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, back: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (back != null) IconButton(onClick = back) {
                        Text("←", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            )
        }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = {
                    content()
                    Spacer(Modifier.height(16.dp))
                }
            )
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun Bullets(@StringRes vararg lines: Int) {
    lines.forEach { Bullet(stringResource(it)) }
}

@Composable
internal fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun <T> Options(title: String, options: List<T>, selected: T, label: (T) -> Int, select: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        options.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = option == selected, role = Role.RadioButton, onClick = { select(option) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(stringResource(label(option)))
            }
        }
    }
}
