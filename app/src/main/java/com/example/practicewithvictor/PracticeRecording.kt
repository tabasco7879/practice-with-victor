package com.example.practicewithvictor

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

private const val SampleRate = 48_000
private const val BytesPerSample = 2
private const val WavHeaderSize = 44
private const val FramesPerRead = SampleRate / 50
private val RecordingNameFormat = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS")

// The caller has obtained RECORD_AUDIO. Run this on an I/O thread.
@SuppressLint("MissingPermission")
internal suspend fun recordPracticeAudio(
    context: Context,
    ready: CompletableDeferred<Boolean>,
    playing: CompletableDeferred<Unit>,
    stopped: CompletableDeferred<Unit>
): String? {
    val captureContext = currentCoroutineContext()
    val temp = File.createTempFile("practice-", ".wav", context.cacheDir)
    try {
        val format = AudioFormat.Builder()
            .setSampleRate(SampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()
        val minimum = AudioRecord.getMinBufferSize(SampleRate, format.channelMask, format.encoding)
        if (minimum <= 0) throw IOException("The microphone does not support 48 kHz mono recording.")

        val samples = ShortArray(FramesPerRead)
        val pcm = ByteBuffer.allocate(samples.size * BytesPerSample).order(ByteOrder.LITTLE_ENDIAN)

        RandomAccessFile(temp, "rw").use { wav ->
            if (stopped.isCompleted || !captureContext.isActive) return null
            wav.seek(WavHeaderSize.toLong())
            val recorder = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minimum, FramesPerRead * BytesPerSample * 4))
                .build()
            try {
                if (stopped.isCompleted || !captureContext.isActive) return null
                if (recorder.state != AudioRecord.STATE_INITIALIZED) throw IOException("Microphone unavailable.")
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IOException("The microphone did not start recording.")
                }
                ready.complete(true)
                while (!stopped.isCompleted && captureContext.isActive) {
                    val read = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                    if (read < 0) throw IOException("Microphone read failed ($read).")
                    if (playing.isCompleted && read > 0) {
                        pcm.clear()
                        for (index in 0 until read) pcm.putShort(samples[index])
                        wav.write(pcm.array(), 0, pcm.position())
                    }
                }
            } finally {
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                } finally {
                    recorder.release()
                }
            }
            val pcmBytes = (wav.length() - WavHeaderSize).coerceAtLeast(0).toInt()
            if (pcmBytes == 0) return null
            wav.seek(0)
            wav.write(pcmWavHeader(pcmBytes, SampleRate))
        }
        return publishRecording(context, temp)
    } finally {
        temp.delete()
    }
}

internal fun pcmWavHeader(pcmBytes: Int, sampleRate: Int): ByteArray =
    ByteBuffer.allocate(WavHeaderSize).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(36 + pcmBytes)
        put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(1) // PCM encoding
        putShort(1) // Mono
        putInt(sampleRate)
        putInt(sampleRate * BytesPerSample)
        putShort(BytesPerSample.toShort())
        putShort((BytesPerSample * 8).toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(pcmBytes)
    }.array()

private fun publishRecording(context: Context, wav: File): String {
    val name = "Twinkle-${LocalDateTime.now().format(RecordingNameFormat)}.wav"
    val resolver = context.contentResolver
    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, name)
        put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Practice with Victor")
        put(MediaStore.Audio.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values) ?: throw IOException("Could not create the WAV file.")
    try {
        val output = resolver.openOutputStream(uri) ?: throw IOException("Could not open the WAV file.")
        output.use { wav.inputStream().use { input -> input.copyTo(it) } }
        val published = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
        if (resolver.update(uri, published, null, null) != 1) throw IOException("Could not publish the WAV file.")
        return name
    } catch (error: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
}
