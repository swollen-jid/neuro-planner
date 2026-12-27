package com.neuroplanner.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.content.getSystemService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class AlertKind { REMINDER, FOCUS }

data class AlertSettings(
    /** null = silent. */
    val reminderSound: Uri?,
    val focusSound: Uri?,
    /** Play on the alarm stream at [volumePercent], ignoring silent/vibrate mode. */
    val overrideSilent: Boolean,
    val volumePercent: Int,
) {
    fun soundFor(kind: AlertKind) = if (kind == AlertKind.REMINDER) reminderSound else focusSound
}

/**
 * Plays alert sounds for reminders and the focus timer. Notification channels are silent; the app plays the
 * chosen sound itself so it can be changed at any time and, if requested, forced through silent mode.
 */
object AlertSound {
    private const val PREFS = "alerts"
    private const val SILENT = "silent"
    private const val MAX_PLAY_MS = 8_000L
    private val lock = Mutex()

    fun load(context: Context): AlertSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun uri(key: String): Uri? = when (val v = p.getString(key, null)) {
            null -> Settings.System.DEFAULT_NOTIFICATION_URI
            SILENT -> null
            else -> Uri.parse(v)
        }
        return AlertSettings(
            reminderSound = uri("reminderSound"),
            focusSound = uri("focusSound"),
            overrideSilent = p.getBoolean("overrideSilent", false),
            volumePercent = p.getInt("volumePercent", 80),
        )
    }

    fun save(context: Context, s: AlertSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("reminderSound", s.reminderSound?.toString() ?: SILENT)
            putString("focusSound", s.focusSound?.toString() ?: SILENT)
            putBoolean("overrideSilent", s.overrideSilent)
            putInt("volumePercent", s.volumePercent.coerceIn(5, 100))
        }
    }

    fun title(context: Context, uri: Uri?): String {
        if (uri == null) return "Silent"
        if (uri == Settings.System.DEFAULT_NOTIFICATION_URI) return "Default notification sound"
        return runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
            ?: uri.lastPathSegment ?: "Custom sound"
    }

    /** Plays the sound for [kind] and suspends until it finishes (at most a few seconds). */
    suspend fun play(context: Context, kind: AlertKind, settings: AlertSettings = load(context)) {
        val uri = settings.soundFor(kind) ?: return
        play(context, uri, settings)
    }

    suspend fun play(context: Context, uri: Uri, settings: AlertSettings) = lock.withLock {
        withContext(Dispatchers.Main) {
            val audio = context.getSystemService<AudioManager>()!!
            // Without override, behave like a normal notification: stay quiet in silent/vibrate mode.
            if (!settings.overrideSilent && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@withContext

            val usage = if (settings.overrideSilent) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            var restoreVolume: Int? = null
            if (settings.overrideSilent) {
                val stream = AudioManager.STREAM_ALARM
                val max = audio.getStreamMaxVolume(stream)
                val target = (max * settings.volumePercent / 100).coerceIn(1, max)
                val current = audio.getStreamVolume(stream)
                if (current != target) {
                    runCatching { audio.setStreamVolume(stream, target, 0) }.onSuccess { restoreVolume = current }
                }
            }

            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).build()
            audio.requestAudioFocus(focus)

            val player = createPlayer(context, uri, attrs)
                ?: createPlayer(context, Settings.System.DEFAULT_NOTIFICATION_URI, attrs)
            try {
                if (player != null) {
                    withTimeoutOrNull(MAX_PLAY_MS) {
                        suspendCancellableCoroutine { cont ->
                            player.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                            player.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                            player.start()
                        }
                    }
                }
            } finally {
                runCatching { player?.stop() }
                player?.release()
                audio.abandonAudioFocusRequest(focus)
                restoreVolume?.let { v -> runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
            }
        }
    }

    private fun createPlayer(context: Context, uri: Uri, attrs: AudioAttributes): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            setDataSource(context, uri)
            prepare()
        }
    }.getOrNull()
}
