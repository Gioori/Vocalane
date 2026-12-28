package io.github.vocalane.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID

data class EncodedVoiceNote(val file: File, val mime: String)

/**
 * Turns raw PCM into a file WhatsApp accepts. Opus in Ogg (like WhatsApp's own voice notes) when the
 * phone has an Opus encoder, AAC in MP4 otherwise.
 */
object VoiceNoteEncoder {
    private const val MAX_AGE_MS = 60L * 60 * 1000

    fun encode(pcm: ByteArray, sampleRate: Int, directory: File): EncodedVoiceNote {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Storage folder unavailable")
        cleanOld(directory)
        val name = "voice-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}"

        val opus = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 24_000)
        }
        if (MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(opus) != null) {
            val file = File(directory, "$name.opus")
            try {
                val packets = mutableListOf<ByteArray>()
                encodeWith(pcm, sampleRate, opus) { _ ->
                    object : Sink {
                        override fun write(data: ByteBuffer, info: MediaCodec.BufferInfo) {
                            packets += ByteArray(info.size).also { data.get(it) }
                        }
                        override fun close() = Unit
                    }
                }
                file.outputStream().buffered().use {
                    OggOpusWriter.write(it, packets, sampleRate, pcm.size / 2L, name.hashCode())
                }
                return EncodedVoiceNote(file, "audio/ogg")
            } catch (_: Exception) {
                file.delete()
            }
        }
        val aac = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 32_000)
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        }
        val file = File(directory, "$name.m4a")
        try {
            encodeWith(pcm, sampleRate, aac) { output ->
                val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val track = muxer.addTrack(output)
                muxer.start()
                object : Sink {
                    override fun write(data: ByteBuffer, info: MediaCodec.BufferInfo) = muxer.writeSampleData(track, data, info)
                    override fun close() {
                        try { muxer.stop() } catch (_: RuntimeException) { }
                        muxer.release()
                    }
                }
            }
            check(file.length() > 0) { "Empty file" }
        } catch (error: Exception) {
            file.delete()
            throw IOException("Audio encoding failed.", error)
        }
        return EncodedVoiceNote(file, "audio/mp4")
    }

    /** Where the encoded packets go. */
    private interface Sink {
        fun write(data: ByteBuffer, info: MediaCodec.BufferInfo)
        fun close()
    }

    private fun encodeWith(pcm: ByteArray, sampleRate: Int, format: MediaFormat, open: (MediaFormat) -> Sink) {
        val codec = MediaCodec.createEncoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        var sink: Sink? = null
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            val bytesPerSecond = sampleRate * 2L
            var offset = 0
            var inputDone = false
            while (true) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        buffer.clear()
                        val size = minOf(buffer.remaining(), 4_096, pcm.size - offset) and 1.inv()
                        val pts = offset * 1_000_000L / bytesPerSecond
                        if (size <= 0) {
                            codec.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            buffer.put(pcm, offset, size)
                            codec.queueInputBuffer(index, 0, size, pts, 0)
                            offset += size
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(sink == null) { "Output format changed twice" }
                        sink = open(codec.outputFormat)
                    }
                    output >= 0 -> {
                        val data = codec.getOutputBuffer(output)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0) {
                            data.position(info.offset)
                            data.limit(info.offset + info.size)
                            checkNotNull(sink).write(data, info)
                        }
                        codec.releaseOutputBuffer(output, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (_: RuntimeException) { }
            codec.release()
            sink?.close()
        }
    }

    /** Voice notes already handed to WhatsApp. Called at startup too, in case the app was closed before deleting one. */
    fun cleanOld(directory: File) {
        val cutoff = System.currentTimeMillis() - MAX_AGE_MS
        directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }
}
