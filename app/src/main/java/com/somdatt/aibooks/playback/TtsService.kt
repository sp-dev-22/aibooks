package com.somdatt.aibooks.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.somdatt.aibooks.MainActivity
import com.somdatt.aibooks.R
import java.util.Locale

/**
 * Foreground service that reads a chapter aloud one small piece at a time.
 * Because it is a foreground service holding a partial wake lock, it keeps
 * going while the app is in the background or the screen is locked.
 */
class TtsService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingStart = false
    private var stopping = false

    private var chunks: List<SpeechChunker.Chunk> = emptyList()
    private var index = 0
    private var bookId = 0L
    private var chapterId = 0L
    private var title = ""
    private var language = "en"
    private var voiceName: String? = null
    private var lastPage = -1

    private var wakeLock: PowerManager.WakeLock? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        tts?.setOnUtteranceProgressListener(progressListener)
        if (ready && pendingStart) {
            pendingStart = false
            speakCurrent()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSpeaking()
                return START_NOT_STICKY
            }

            ACTION_SPEAK -> {
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "AiBooks" }
                language = intent.getStringExtra(EXTRA_LANG) ?: "en"
                voiceName = intent.getStringExtra(EXTRA_VOICE)
                bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L)
                chapterId = intent.getLongExtra(EXTRA_CHAPTER_ID, 0L)
                chunks = SpeechChunker.paragraphs(intent.getStringExtra(EXTRA_TEXT).orEmpty())
                index = intent.getIntExtra(EXTRA_START_INDEX, 0)
                    .coerceIn(0, (chunks.size - 1).coerceAtLeast(0))

                if (chunks.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                stopping = false
                lastPage = -1
                acquireWakeLock()
                startForeground(NOTIFICATION_ID, buildNotification())
                if (ready) speakCurrent() else pendingStart = true
            }
        }
        return START_STICKY
    }

    // ------------------------------------------------------------ speaking

    private fun speakCurrent() {
        val engine = tts ?: return
        if (stopping) return

        if (index >= chunks.size) {
            finish()
            return
        }

        if (index == 0) applyVoice(engine)
        runCatching { engine.setLanguage(localeFor(language)) }

        TtsController.publish(
            TtsController.State(
                bookId = bookId,
                chapterId = chapterId,
                chunkIndex = index,
                chunkCount = chunks.size,
                playing = true,
            ),
        )
        updateNotificationIfPageChanged()
        engine.speak(chunks[index].text, TextToSpeech.QUEUE_FLUSH, null, utteranceId(index))
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            main.post {
                if (stopping) return@post
                index++
                speakCurrent()
            }
        }

        override fun onError(utteranceId: String?) {
            main.post {
                if (stopping) return@post
                index++
                speakCurrent()
            }
        }
    }

    private fun stopSpeaking() {
        stopping = true
        tts?.stop()
        TtsController.pause(bookId, chapterId, index, chunks.size)
        releaseWakeLock()
        stopForegroundCompat()
        stopSelf()
    }

    private fun finish() {
        stopping = true
        TtsController.pause(bookId, chapterId, (chunks.size - 1).coerceAtLeast(0), chunks.size)
        releaseWakeLock()
        stopForegroundCompat()
        stopSelf()
    }

    private fun applyVoice(engine: TextToSpeech) {
        val wanted = voiceName?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            val voices = engine.voices ?: return@runCatching
            val match = voices.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
                ?: voices.firstOrNull { it.name.contains(wanted, ignoreCase = true) }
            match?.let { engine.voice = it }
        }
    }

    private fun utteranceId(chunkIndex: Int) = "aibooks-chunk-$chunkIndex"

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

    // -------------------------------------------------------- notification

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Read aloud", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    private fun buildNotification(): Notification {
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
        val page = SpeechChunker.pageOf(index) + 1
        val pages = SpeechChunker.pageCount(chunks.size)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(getString(R.string.tts_notification_text, page, pages))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(open)
            .addAction(0, getString(R.string.reader_stop), stop)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotificationIfPageChanged() {
        val page = SpeechChunker.pageOf(index)
        if (page == lastPage) return
        lastPage = page
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    // ----------------------------------------------------------- wake lock

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKE_LOCK_TIMEOUT_MS) }
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        stopping = true
        releaseWakeLock()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SPEAK = "com.somdatt.aibooks.action.SPEAK"
        const val ACTION_STOP = "com.somdatt.aibooks.action.STOP"
        private const val EXTRA_TEXT = "extra_text"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_LANG = "extra_lang"
        private const val EXTRA_VOICE = "extra_voice"
        private const val EXTRA_BOOK_ID = "extra_book_id"
        private const val EXTRA_CHAPTER_ID = "extra_chapter_id"
        private const val EXTRA_START_INDEX = "extra_start_index"
        private const val CHANNEL_ID = "aibooks_read_aloud"
        private const val NOTIFICATION_ID = 41
        private const val WAKE_LOCK_TAG = "aibooks:readAloud"
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        fun speak(
            context: Context,
            bookId: Long,
            chapterId: Long,
            title: String,
            text: String,
            startChunkIndex: Int,
            language: String,
            voice: String?,
        ) {
            val intent = Intent(context, TtsService::class.java)
                .setAction(ACTION_SPEAK)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_LANG, language)
                .putExtra(EXTRA_VOICE, voice)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_CHAPTER_ID, chapterId)
                .putExtra(EXTRA_START_INDEX, startChunkIndex)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TtsService::class.java).setAction(ACTION_STOP))
        }
    }
}
