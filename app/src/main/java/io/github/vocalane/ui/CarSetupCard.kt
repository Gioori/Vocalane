package io.github.vocalane.ui

import io.github.vocalane.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vocalane.car.CarMediaService
import io.github.vocalane.whatsapp.WhatsAppSendAccessibilityService

/** Checklist on the phone for the three things the Android Auto reply flow needs. */
@Composable
fun CarSetupCard(alwaysExpanded: Boolean = false) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val microphone = remember(refresh) {
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifications = remember(refresh) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    val accessibility = remember(refresh) { accessibilityEnabled(context) }
    val battery = remember(refresh) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    val done = listOf(microphone, notifications, accessibility, battery).count { it }
    val ready = done == 4
    val armed by CarMediaService.armed.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var disclosing by remember { mutableIntStateOf(0) }
    if (disclosing != 0) {
        val a11y = disclosing == R.string.disclose_a11y
        Disclosure(
            if (a11y) R.string.disclose_a11y_title else R.string.disclose_notif_title, disclosing,
            agree = {
                disclosing = 0
                context.startActivity(
                    Intent(if (a11y) Settings.ACTION_ACCESSIBILITY_SETTINGS else Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                )
            },
            decline = { disclosing = 0 }
        )
    }
    val showSteps = !ready || expanded || alwaysExpanded

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Android Auto", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (ready) stringResource(R.string.setup_ready)
                        else stringResource(R.string.setup_intro),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                StatusPill(if (ready) stringResource(R.string.ready) else stringResource(R.string.setup_progress, done), ready)
            }
            if (microphone) {
                Text(
                    stringResource(if (armed) R.string.media_armed_hint else R.string.media_arm_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                FilledTonalButton(
                    onClick = { if (armed) CarMediaService.disarm(context) else CarMediaService.arm(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(if (armed) R.string.media_turn_off else R.string.media_arm))
                }
            }
            if (showSteps) {
                SetupStep(1, stringResource(R.string.step_mic), stringResource(R.string.step_mic_detail), microphone) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }
                SetupStep(2, stringResource(R.string.step_notif), stringResource(R.string.step_notif_detail), notifications) {
                    disclosing = R.string.disclose_notif
                }
                SetupStep(3, stringResource(R.string.step_a11y), stringResource(R.string.step_a11y_detail), accessibility) {
                    disclosing = R.string.disclose_a11y
                }
                SetupStep(4, stringResource(R.string.step_battery), stringResource(R.string.step_battery_detail), battery) {
                    openBatterySettings(context)
                }
                if (!notifications || !accessibility) {
                    Text(
                        stringResource(R.string.restricted_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    stringResource(R.string.smartlock_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (ready && !alwaysExpanded) {
                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (expanded) stringResource(R.string.hide_details) else stringResource(R.string.show_details))
                }
            }
        }
    }
}

private fun accessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, WhatsAppSendAccessibilityService::class.java)
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
}

@android.annotation.SuppressLint("BatteryLife") // Not distributed on Google Play.
private fun openBatterySettings(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
    try {
        context.startActivity(request)
    } catch (_: RuntimeException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
    }
}
