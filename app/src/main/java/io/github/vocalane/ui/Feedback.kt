package io.github.vocalane.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.vocalane.BuildConfig
import io.github.vocalane.R
import java.net.URLEncoder

/** Links that open the browser or the mail app: Vocalane itself never goes online. */
internal object Feedback {
    const val EMAIL = "vocalane@proton.me"
    private const val FORM = "https://github.com/Gioori/Vocalane/issues/new?template=feedback.yml"

    /** The public form, with the fields "device" and "version" of feedback.yml already filled in. */
    fun formUrl(device: String, version: String) = "$FORM&device=${encode(device)}&version=${encode(version)}"

    fun mailUrl(subject: String, body: String) = "mailto:$EMAIL?subject=${encode(subject)}&body=${encode(body)}"

    fun device(manufacturer: String, model: String, android: String) =
        "${manufacturer.replaceFirstChar(Char::uppercase)} $model, Android $android"

    /** %20 for spaces: mail apps show a "+" as it is. */
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}

/** Lets the user choose between the public page and a private email, and says what is filled in. */
@Composable
internal fun FeedbackDialog(close: () -> Unit) {
    val context = LocalContext.current
    val device = Feedback.device(Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE)
    val version = BuildConfig.VERSION_NAME
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.feedback_title)) },
        text = { Text(stringResource(R.string.feedback_text)) },
        confirmButton = {
            TextButton(onClick = { close(); context.openLink(Intent.ACTION_VIEW, Feedback.formUrl(device, version)) }) {
                Text(stringResource(R.string.feedback_github))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                close()
                context.openLink(Intent.ACTION_SENDTO, Feedback.mailUrl("Vocalane $version", "\n\n$device\nVocalane $version"))
            }) { Text(stringResource(R.string.feedback_email)) }
        }
    )
}

private fun Context.openLink(action: String, url: String) {
    try {
        startActivity(Intent(action, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, getString(R.string.feedback_no_app, Feedback.EMAIL), Toast.LENGTH_LONG).show()
    }
}
