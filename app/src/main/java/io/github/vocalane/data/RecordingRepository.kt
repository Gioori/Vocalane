package io.github.vocalane.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.StatFs
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.util.UUID

data class Recording(val file: File, val createdMs: Long, val saved: Boolean)

class RecordingRepository(context: Context) {
    private val app = context.applicationContext
    private val directory = File(app.filesDir, "recordings")
    private val staging = File(app.filesDir, "capture")
    private val markerDirectory = File(app.filesDir, "saved")

    fun createDraft(): File {
        if (!staging.isDirectory && !staging.mkdirs()) throw IOException("Storage folder unavailable")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Storage folder unavailable")
        if (!hasSpace()) throw IOException("Not enough storage.")
        return File.createTempFile("capture-", ".part", staging)
    }

    fun hasSpace(): Boolean = StatFs(app.filesDir.absolutePath).availableBytes >= 8L * 1024 * 1024

    fun commit(draft: File): File {
        require(draft.parentFile == staging)
        val destination = File(directory, "Vocalane-${System.currentTimeMillis()}-${UUID.randomUUID()}.m4a")
        if (!draft.renameTo(destination)) throw IOException("Could not save the file.")
        return destination
    }

    fun list(): List<Recording> = directory.listFiles { file ->
        file.isFile && file.extension == "m4a"
    }.orEmpty().map { Recording(it, it.lastModified(), marker(it).isFile) }
        .sortedByDescending { it.createdMs }

    fun keep(file: File) {
        require(file.parentFile == directory && file.isFile)
        if (!markerDirectory.isDirectory && !markerDirectory.mkdirs()) throw IOException("Storage folder unavailable")
        marker(file).createNewFile()
    }

    fun delete(file: File) {
        require(file.parentFile == directory)
        if (file.exists() && !file.delete()) throw IOException("Could not delete the recording.")
        marker(file).delete()
    }

    /** Deletes every recording, kept ones too, and the voice notes made in the car. */
    fun eraseAll() {
        listOf(directory, staging, markerDirectory, File(app.filesDir, "replies")).forEach { it.deleteRecursively() }
    }

    fun cleanExpired(excluded: File?) {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        list().filter { !it.saved && it.createdMs < cutoff && it.file != excluded }
            .forEach { delete(it.file) }
    }

    // Called once per process, before any recorder can create its own draft.
    fun removeInterruptedDrafts(): Boolean {
        val drafts = staging.listFiles { file -> file.extension == "part" }.orEmpty()
        drafts.forEach { it.delete() }
        return drafts.isNotEmpty()
    }

    private fun marker(file: File) = File(markerDirectory, file.name)

    fun durationMs(file: File): Long {
        if (!file.isFile || file.length() == 0L) return 0
        val reader = MediaExtractor()
        return try {
            reader.setDataSource(app, file.toUri(), null)
            for (index in 0 until reader.trackCount) {
                val format = reader.getTrackFormat(index)
                if (format.getString(MediaFormat.KEY_MIME) != MediaFormat.MIMETYPE_AUDIO_AAC) continue
                if (!format.containsKey(MediaFormat.KEY_DURATION)) continue
                reader.selectTrack(index)
                if (reader.sampleSize > 0L) return format.getLong(MediaFormat.KEY_DURATION) / 1000
                reader.unselectTrack(index)
            }
            0
        } catch (_: IOException) {
            0
        } catch (_: RuntimeException) {
            0
        } finally {
            reader.release()
        }
    }
}
