package io.github.vocalane.sharing

import androidx.annotation.StringRes
import io.github.vocalane.R
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.vocalane.BuildConfig
import java.io.File

class RecordingFileProvider : FileProvider() {
    // Some Android versions don't map .opus; WhatsApp needs audio/ogg to treat it as a voice note.
    override fun getType(uri: Uri): String? =
        if (uri.path?.endsWith(".opus") == true) "audio/ogg" else super.getType(uri)
}

enum class ShareTarget(@StringRes val label: Int, val packageName: String?) {
    STANDARD(R.string.whatsapp, "com.whatsapp"),
    BUSINESS(R.string.whatsapp_business, "com.whatsapp.w4b"),
    CHOOSER(R.string.share_other_apps, null)
}

class WhatsAppShareManager(private val context: Context) {
    fun sendIntent(file: File, target: ShareTarget): Intent {
        require(file.isFile)
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file)
        return probe(target).apply {
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, context.getString(R.string.share_clip_label), uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun available(target: ShareTarget): Boolean = probe(target).resolveActivity(context.packageManager) != null

    fun launchIntent(file: File, target: ShareTarget): Intent {
        val send = sendIntent(file, target)
        return if (target == ShareTarget.CHOOSER) Intent.createChooser(send, context.getString(R.string.share_title)) else send
    }

    private fun probe(target: ShareTarget): Intent =
        Intent(Intent.ACTION_SEND).setType("audio/mp4").setPackage(target.packageName)
}
