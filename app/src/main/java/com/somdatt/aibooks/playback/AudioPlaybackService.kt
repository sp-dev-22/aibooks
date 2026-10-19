package com.somdatt.aibooks.playback

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Keeps an ExoPlayer alive behind a MediaSession so audiobooks keep playing
 * (with a system notification and lock-screen controls) when the app is not
 * in the foreground.
 */
class AudioPlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player = exo
        session = MediaSession.Builder(this, exo).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        player?.let {
            if (!it.playWhenReady || it.mediaItemCount == 0) stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player?.release()
            release()
        }
        session = null
        player = null
        super.onDestroy()
    }
}
