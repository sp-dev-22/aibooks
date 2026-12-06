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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that reads a chapter aloud one paragraph at a time.
 *
 * The engine itself is not created here: it lives in [TtsEngine], already
 * warmed, so tapping Read aloud does not pay the cost of binding to the
 * system speech service. This service only drives the queue and owns the
 * notification and the wake lock, which is what keeps it going with the app
 * in the background and the screen locked.
 */
class TtsService : Service() {

    private var chunks: List<SpeechChunker.Chunk> = emptyList()
    private var index = 0
    private var bookId = 0L
    private var chapterId = 0L
    private var title = ""
    private var language = "en"
    private var voiceName: String? = null
    private var voiceGender: String? = null
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var lastPage = -1
    private var stopping = false
    private var listenerAttached = false

    private var wakeLock: PowerManager.WakeLock? = null
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // Normally already warm by now; this is the safety net.
        TtsEngine.warmUp(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSpeaking()
                return START_NOT_STICKY
            }

            ACTION_SPEAK -> {
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "AiBooks" }
                language = intent.getStringExtra(EXTRA_LANG) ?: "en"
                voiceName = intent.getStringExtra(EXTRA_VOICE)
                voiceGender = intent.getStringExtra(EXTRA_GENDER)?.takeIf { it.isNotBlank() }
                speechRate = intent.getFloatExtra(EXTRA_RATE, 1.0f)
                speechPitch = intent.getFloatExtra(EXTRA_PITCH, 1.0f)
                bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L)
                chapterId = intent.getLongExtra(EXTRA_CHAPTER_ID, 0L)
                val startAt = intent.getIntExtra(EXTRA_START_INDEX, 0)

                stopping = false
                lastPage = -1
                listenerAttached = false
                TtsController.reportError(null)

                // Go foreground first: the notification must exist promptly,
                // and the split below is not worth blocking on.
                acquireWakeLock()
                startForeground(NOTIFICATION_ID, buildNotification())

                scope.launch {
                    chunks = withContext(Dispatchers.Default) { SpeechChunker.paragraphs(text) }
                    if (chunks.isEmpty()) {
                        finish()
                        return@launch
                    }
                    index = startAt.coerceIn(0, chunks.size - 1)
                    TtsEngine.whenReady(
                        onFailed = {
                            TtsController.reportError(getString(R.string.tts_no_engine))
                            finish()
                        },
                        action = { beginSpeaking() },
                    )
                }
            }
        }
        return START_STICKY
    }

    // ------------------------------------------------------------ speaking

    private fun beginSpeaking() {
        val engine = TtsEngine.current() ?: run {
            TtsController.reportError(getString(R.string.tts_no_engine))
            finish()
            return
        }
        if (!listenerAttached) {
            engine.setOnUtteranceProgressListener(progressListener)
            listenerAttached = true
        }
        // Language, voice, rate and pitch are applied once per run, not
        // once per paragraph: all of them are cross-process calls into the
        // engine. Rate/pitch come from the per-book override when one is
        // set, otherwise the global values.
        TtsEngine.configure(language, voiceName, voiceGender)
        TtsEngine.applyRatePitch(speechRate, speechPitch)
        speakCurrent()
    }

    private fun speakCurrent() {
        val engine = TtsEngine.current() ?: return
        if (stopping) return

        // Draw blocks are pictures, not prose: skip them silently instead
        // of reading the ```draw code aloud.
        while (index < chunks.size && SpeechChunker.isDrawBlock(chunks[index].text)) {
            index++
        }
        if (index >= chunks.size) {
            finish()
            return
        }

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

        val queued = engine.speak(chunks[index].text, TextToSpeech.QUEUE_FLUSH, null, utteranceId(index))
        if (queued == TextToSpeech.ERROR) {
            TtsController.reportError(getString(R.string.tts_speak_failed))
            finish()
        }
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
        TtsEngine.current()?.stop()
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

    private fun utteranceId(chunkIndex: Int) = "aibooks-chunk-$chunkIndex"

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
        scope.cancel()
        // The engine stays warm on purpose: the next tap should be instant.
        super.onDestroy()
    }

    companion object {
        const val ACTION_SPEAK = "com.somdatt.aibooks.action.SPEAK"
        const val ACTION_STOP = "com.somdatt.aibooks.action.STOP"
        private const val EXTRA_TEXT = "extra_text"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_LANG = "extra_lang"
        private const val EXTRA_VOICE = "extra_voice"
        private const val EXTRA_GENDER = "extra_gender"
        private const val EXTRA_RATE = "extra_rate"
        private const val EXTRA_PITCH = "extra_pitch"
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
            rate: Float = 1.0f,
            pitch: Float = 1.0f,
            gender: String? = null,
        ) {
            // Start the engine binding now, so it overlaps with the service
            // starting rather than happening after it.
            TtsEngine.warmUp(context.applicationContext)

            val intent = Intent(context, TtsService::class.java)
                .setAction(ACTION_SPEAK)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_LANG, language)
                .putExtra(EXTRA_VOICE, voice)
                .putExtra(EXTRA_GENDER, gender)
                .putExtra(EXTRA_RATE, rate)
                .putExtra(EXTRA_PITCH, pitch)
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
