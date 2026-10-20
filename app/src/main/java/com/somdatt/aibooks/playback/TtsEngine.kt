package com.somdatt.aibooks.playback

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * One text-to-speech engine for the whole app, kept warm.
 *
 * Building a TextToSpeech instance is the expensive part of reading aloud:
 * the constructor queries the installed engines and then binds, across
 * processes, to the engine service. Doing that on the tap that starts
 * playback is exactly why other apps feel faster — they already hold the
 * binding. See the TextToSpeech reference, which notes that the constructor
 * "will also initialize the associated TextToSpeech engine if it isn't
 * already running".
 *
 * The other two slow calls are cached here too: setLanguage() is implemented
 * on top of setVoice(), which asks the engine service to load the voice, and
 * getVoices() is another cross-process call. Neither belongs in a per
 * paragraph loop.
 */
object TtsEngine {

    enum class State { IDLE, READY, FAILED }

    @Volatile
    private var state: State = State.IDLE

    private var engine: TextToSpeech? = null
    private val pending = mutableListOf<(Boolean) -> Unit>()

    private var voices: Set<Voice>? = null
    private var configuredLanguage: String? = null
    private var configuredVoice: String? = null

    val isReady: Boolean get() = state == State.READY

    /** Starts the engine if it is not already running. Cheap to call often. */
    @Synchronized
    fun warmUp(context: Context) {
        if (engine != null) return
        // The application context, so a destroyed service can never leak here.
        engine = TextToSpeech(context.applicationContext) { status ->
            state = if (status == TextToSpeech.SUCCESS) State.READY else State.FAILED
            if (state == State.READY) {
                runCatching {
                    engine?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build(),
                    )
                }
            }
            val work = pending.toList()
            pending.clear()
            work.forEach { it(state == State.READY) }
        }
    }

    /**
     * Runs [action] as soon as the engine is ready, or [onFailed] if it never
     * will be. Fires immediately when the engine is already warm.
     */
    @Synchronized
    fun whenReady(onFailed: () -> Unit = {}, action: () -> Unit) {
        when (state) {
            State.READY -> action()
            State.FAILED -> onFailed()
            State.IDLE -> pending += { ok -> if (ok) action() else onFailed() }
        }
    }

    fun current(): TextToSpeech? = engine?.takeIf { state == State.READY }

    /**
     * Applies the language and voice only when they actually change. An
     * on-device voice is preferred, because a network voice adds a round trip
     * before the first sound comes out.
     */
    fun configure(language: String, voiceName: String?) {
        val engine = current() ?: return
        val wanted = voiceName?.takeIf { it.isNotBlank() }
        if (configuredLanguage == language && configuredVoice == wanted) return

        val locale = localeFor(language)
        val chosen = if (wanted != null) {
            findVoiceByName(engine, wanted)
        } else {
            bestOnDeviceVoice(engine, locale)
        }

        runCatching {
            if (chosen != null) engine.voice = chosen else engine.setLanguage(locale)
        }

        configuredLanguage = language
        configuredVoice = wanted
    }

    private fun voiceList(engine: TextToSpeech): Set<Voice>? {
        voices?.let { return it }
        val loaded = runCatching { engine.voices }.getOrNull() ?: return null
        voices = loaded
        return loaded
    }

    private fun findVoiceByName(engine: TextToSpeech, name: String): Voice? {
        val all = voiceList(engine) ?: return null
        return all.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: all.firstOrNull { it.name.contains(name, ignoreCase = true) }
    }

    private fun bestOnDeviceVoice(engine: TextToSpeech, locale: Locale): Voice? {
        val all = voiceList(engine) ?: return null
        val sameLanguage = all.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
        if (sameLanguage.isEmpty()) return null
        return sameLanguage.minWithOrNull(
            compareBy(
                { it.isNetworkConnectionRequired },
                { if (it.locale.country.equals(locale.country, ignoreCase = true)) 0 else 1 },
                { it.latency },
                { -it.quality },
            ),
        )
    }

    fun localeFor(name: String): Locale {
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

    /** Releases the engine. Only for a deliberate shutdown. */
    @Synchronized
    fun release() {
        engine?.shutdown()
        engine = null
        state = State.IDLE
        voices = null
        configuredLanguage = null
        configuredVoice = null
        pending.clear()
    }
}
