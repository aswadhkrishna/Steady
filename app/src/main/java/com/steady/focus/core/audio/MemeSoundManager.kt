package com.steady.focus.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SoundClip
import java.io.File
import java.util.UUID

class MemeSoundManager(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun areHeadphonesConnected(): Boolean {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                } else {
                    false
                }
            }
        }
    }

    fun importClip(uri: Uri, bucket: SoundBucket): Result<SoundClip> = runCatching {
        val displayName = resolveDisplayName(uri) ?: "clip_${System.currentTimeMillis()}.mp3"
        val extension = displayName.substringAfterLast('.', "mp3").lowercase()
        require(extension in SUPPORTED_EXTENSIONS) {
            "Unsupported audio format .$extension. Use .mp3, .ogg, or .wav."
        }

        val bucketDir = File(context.filesDir, "sounds/${bucket.name.lowercase()}").apply {
            if (!exists()) mkdirs()
        }

        val id = UUID.randomUUID().toString()
        val targetFile = File(bucketDir, "$id.$extension")

        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open selected audio file.")

        SoundClip(
            id = id,
            displayName = displayName,
            filePath = targetFile.absolutePath,
            bucket = bucket,
            addedAtMillis = System.currentTimeMillis()
        )
    }

    fun deleteClip(clip: SoundClip) {
        runCatching {
            val file = File(clip.filePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    /**
     * Routes audio strictly by headphone state:
     * - Headphones connected: Explicit clips are eligible (preferred if present, else Clean).
     * - No headphones connected: Only Clean clips can ever play.
     */
    fun playRoastSound(clips: List<SoundClip>): SoundBucket? = playRoastClip(clips)

    fun playRoastClip(clips: List<SoundClip>): SoundBucket? {
        val headphonesOn = areHeadphonesConnected()
        val existingClips = clips.filter { File(it.filePath).exists() }
        if (existingClips.isEmpty()) return null

        val cleanClips = existingClips.filter { it.bucket == SoundBucket.CLEAN }
        val explicitClips = existingClips.filter { it.bucket == SoundBucket.EXPLICIT }

        val chosen = if (headphonesOn) {
            when {
                explicitClips.isNotEmpty() -> explicitClips.random()
                cleanClips.isNotEmpty() -> cleanClips.random()
                else -> null
            }
        } else {
            cleanClips.randomOrNull()
        } ?: return null

        playFile(chosen.filePath)
        return chosen.bucket
    }

    fun playPreview(clip: SoundClip, onComplete: () -> Unit = {}) {
        if (clip.bucket == SoundBucket.EXPLICIT && !areHeadphonesConnected()) {
            onComplete()
            return
        }
        val file = File(clip.filePath)
        if (!file.exists()) {
            onComplete()
            return
        }
        playFile(file.absolutePath, onComplete)
    }

    fun stop() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null
    }

    private fun playFile(path: String, onComplete: () -> Unit = {}) {
        stop()
        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(path)
                setOnCompletionListener {
                    stop()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onComplete()
                    true
                }
                prepare()
                start()
            }
        }.onFailure {
            stop()
            onComplete()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "ogg", "wav")
    }
}
