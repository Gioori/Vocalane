package io.github.vocalane.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.vocalane.R

internal enum class Legal(@StringRes val title: Int, @ArrayRes val text: Int) {
    TERMS(R.string.terms_title, R.array.terms),
    PRIVACY(R.string.privacy_page_title, R.array.privacy),
    THIRD_PARTIES(R.string.third_title, R.array.third)
}

@Composable
internal fun LegalPage(legal: Legal, back: () -> Unit) {
    Page(stringResource(legal.title), back) {
        Text(
            stringResource(R.string.legal_updated),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        stringArrayResource(legal.text).forEach { item ->
            Section(item.substringBefore('|')) {
                Text(item.substringAfter('|'), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Shown until the user accepts: nothing else in the app is reachable before. */
@Composable
internal fun WelcomePage(accept: () -> Unit, exit: () -> Unit) {
    var reading by rememberSaveable { mutableStateOf<Legal?>(null) }
    var terms by rememberSaveable { mutableStateOf(false) }
    var risk by rememberSaveable { mutableStateOf(false) }
    reading?.let { legal ->
        BackHandler { reading = null }
        return LegalPage(legal) { reading = null }
    }
    Page(stringResource(R.string.app_name), back = null) {
        AppLogo(72)
        Heading(stringResource(R.string.welcome_title))
        Text(stringResource(R.string.welcome_intro))
        stringArrayResource(R.array.welcome_points).forEach { Bullet(it) }
        Column {
            Legal.entries.forEach { legal ->
                TextButton(onClick = { reading = legal }) { Text(stringResource(legal.title)) }
            }
        }
        Check(R.string.welcome_accept_terms, terms) { terms = it }
        Check(R.string.welcome_accept_risk, risk) { risk = it }
        Button(onClick = accept, enabled = terms && risk, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.welcome_continue))
        }
        TextButton(onClick = exit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.welcome_exit)) }
    }
}

@Composable
private fun Check(@StringRes text: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Says what a sensitive permission is for before Android's own screen opens. */
@Composable
internal fun Disclosure(@StringRes title: Int, @StringRes text: Int, agree: () -> Unit, decline: () -> Unit) {
    AlertDialog(
        onDismissRequest = decline,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = agree) { Text(stringResource(R.string.disclose_agree)) } },
        dismissButton = { TextButton(onClick = decline) { Text(stringResource(R.string.disclose_decline)) } }
    )
}

/** How to let the phone be unlocked in the car, for people who keep it locked. */
@Composable
internal fun SmartLockPage(back: () -> Unit) {
    Page(stringResource(R.string.lock_title), back) {
        stringArrayResource(R.array.lock_guide).forEach { item ->
            Section(item.substringBefore('|')) {
                Text(item.substringAfter('|'), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
