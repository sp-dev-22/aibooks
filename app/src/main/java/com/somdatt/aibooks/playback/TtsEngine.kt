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
    private var configuredGender: String? = null
    private var configuredRate: Float = 1.0f
    private var configuredPitch: Float = 1.0f

    /** Speech rate and pitch, clamped to the range the sliders offer. */
    const val MIN_RATE: Float = 0.5f
    const val MAX_RATE: Float = 2.0f
    const val MIN_PITCH: Float = 0.5f
    const val MAX_PITCH: Float = 2.0f

    val isReady: Boolean get() = state == State.READY

    /** Starts the engine if it is not already running. Cheap to call often. */
    @Synchronized
    fun warmUp(context: Context) {
        if (engine != null) return
        // The application context, so a destroyed service can never leak here.
        // Guarded: on devices with no TTS engine installed the constructor
        // can throw, and warming up must never crash the reader.
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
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
        }.getOrElse {
            state = State.FAILED
            val work = pending.toList()
            pending.clear()
            work.forEach { it(false) }
            null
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
     * Applies the language, voice and voice gender only when they actually
     * change. An on-device voice is preferred, because a network voice adds
     * a round trip before the first sound comes out.
     *
     * Voice choice, in order: an explicit voice name, then a voice matching
     * [gender] ("male"/"female", anything else means no preference), then
     * the best on-device voice for the language. When nothing matches, the
     * engine keeps its default voice — never a crash.
     */
    fun configure(language: String, voiceName: String?, gender: String? = null) {
        val engine = current() ?: return
        val wanted = voiceName?.takeIf { it.isNotBlank() }
        val wantedGender = gender?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        if (configuredLanguage == language && configuredVoice == wanted &&
            configuredGender == wantedGender
        ) return

        val locale = localeFor(language)
        val chosen = if (wanted != null) {
            findVoiceByName(engine, wanted)
        } else {
            pickVoiceForGender(wantedGender.orEmpty(), voiceList(engine).orEmpty())
                ?.takeIf { it.locale.language.equals(locale.language, ignoreCase = true) }
                ?: pickVoiceForGender(wantedGender.orEmpty(), voiceList(engine).orEmpty())
                ?: bestOnDeviceVoice(engine, locale)
        }

        runCatching {
            if (chosen != null) engine.voice = chosen else engine.setLanguage(locale)
        }

        configuredLanguage = language
        configuredVoice = wanted
        configuredGender = wantedGender
    }

    /**
     * Picks a voice whose name hints at the requested gender. Voice names
     * are the only gender signal the engine offers, and most on-device
     * voices carry none at all — "female" contains "male", so the male
     * search explicitly excludes female-named voices. Returns null when no
     * voice matches; callers must fall back to the default voice.
     */
    fun pickVoiceForGender(gender: String, voices: Set<Voice>): Voice? {
        val want = gender.trim().lowercase(Locale.ROOT)
        if (want != "male" && want != "female") return null
        val femaleHints = listOf("female", "woman", "girl", "femme", "lady")
        val maleHints = listOf("male", "man", "boy", "masculin")
        val hints = if (want == "female") femaleHints else maleHints
        return voices.firstOrNull { voice ->
            val name = voice.name.lowercase(Locale.ROOT)
            if (want == "male" && femaleHints.any { name.contains(it) }) {
                false
            } else {
                hints.any { name.contains(it) }
            }
        }
    }

    /**
     * Applies the effective speech rate and pitch — the per-book override
     * when one is set, otherwise the global values. Called every time
     * speech starts; repeat calls with the same values are skipped because
     * both setters are cross-process calls into the engine.
     */
    fun applyRatePitch(rate: Float, pitch: Float) {
        val engine = current() ?: return
        val wantedRate = rate.coerceIn(MIN_RATE, MAX_RATE)
        val wantedPitch = pitch.coerceIn(MIN_PITCH, MAX_PITCH)
        if (wantedRate == configuredRate && wantedPitch == configuredPitch) return
        runCatching {
            engine.setSpeechRate(wantedRate)
            engine.setPitch(wantedPitch)
        }
        configuredRate = wantedRate
        configuredPitch = wantedPitch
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
        configuredGender = null
        configuredRate = 1.0f
        configuredPitch = 1.0f
        pending.clear()
    }
}
