package com.somdatt.aibooks.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.somdatt.aibooks.MainActivity
import com.somdatt.aibooks.R
import java.util.Locale

/**
 * Foreground service that performs on-device read-aloud. Because it is a
 * foreground service with a notification, speech keeps running while the app
 * is in the background or the screen is off.
 */
class TtsService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null
    private var pendingLang: String = "en"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        pendingText?.let {
            val text = it
            pendingText = null
            speakNow(text, pendingLang)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                tts?.stop()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SPEAK -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "AiBooks" }
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                val lang = intent.getStringExtra(EXTRA_LANG) ?: "en"
                startForeground(NOTIFICATION_ID, buildNotification(title))
                if (ready) speakNow(text, lang) else {
                    pendingText = text
                    pendingLang = lang
                }
            }
        }
        return START_STICKY
    }

    private fun speakNow(text: String, lang: String) {
        val engine = tts ?: return
        runCatching {
            val locale = localeFor(lang)
            engine.setLanguage(locale)
            engine.setSpeechRate(1.0f)
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onError(utteranceId: String?) = stopSelf()
            override fun onDone(utteranceId: String?) = stopSelf()
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    private fun localeFor(name: String): Locale {
        val tag = when (name.trim().lowercase(Locale.ROOT)) {
            "hindi", "hi", "hi-in" -> "hi-IN"
            "tamil", "ta" -> "ta-IN"
            "bengali", "bangla", "bn" -> "bn-IN"
            "marathi", "mr" -> "mr-IN"
            "telugu", "te" -> "te-IN"
            "gujarati", "gu" -> "gu-IN"
            "kannada", "kn" -> "kn-IN"
            "malayalam", "ml" -> "ml-IN"
            "urdu", "ur" -> "ur-IN"
            "punjabi", "pa" -> "pa-IN"
            "odia", "oriya", "or" -> "or-IN"
            else -> "en-IN"
        }
        return Locale.forLanguageTag(tag)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Read aloud",
                    NotificationManager.IMPORTANCE_LOW,
                )
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, TtsService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("Reading aloud")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SPEAK = "com.somdatt.aibooks.action.SPEAK"
        const val ACTION_STOP = "com.somdatt.aibooks.action.STOP"
        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_LANG = "extra_lang"
        private const val CHANNEL_ID = "aibooks_read_aloud"
        private const val NOTIFICATION_ID = 41
        private const val UTTERANCE_ID = "aibooks_utterance"

        fun speak(context: Context, title: String, text: String, language: String) {
            val intent = Intent(context, TtsService::class.java)
                .setAction(ACTION_SPEAK)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_LANG, language)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, TtsService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
