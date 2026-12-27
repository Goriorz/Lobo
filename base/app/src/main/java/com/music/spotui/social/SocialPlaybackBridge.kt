package com.music.spotui.social

import android.content.Context
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight background bridge watching Lobo's unified playback state (`Graph.currentSongState` +
 * `SongPlayer`) and forwarding live updates to **Discord Rich Presence** and **Last.fm /
 * ListenBrainz Scrobbling** across all audio sources (Spotify, YouTube Music, Lossless Extensions,
 * Downloads, and Local Files).
 */
object SocialPlaybackBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var started = false

    fun start(context: Context) {
        val app = context.applicationContext
        DiscordRpcPref.ensureLoaded(app)
        ScrobblePref.ensureLoaded(app)
        if (started) return
        started = true

        scope.launch {
            while (isActive) {
                val rpcOn = DiscordRpcPref.enabled && DiscordRpcPref.token.isNotBlank()
                val scrobbleOn = (ScrobblePref.lastFmEnabled && ScrobblePref.lastFmSessionKey.isNotBlank()) ||
                    (ScrobblePref.listenBrainzEnabled && ScrobblePref.listenBrainzToken.isNotBlank())
                if (!rpcOn && !scrobbleOn) {
                    delay(4_000L)
                    continue
                }
                val st = Graph.currentSongState
                val title = st.title.value
                val artist = st.singer.value
                val album = st.album.value
                val cover = st.coverUri.value
                val playing = st.playingState.value && !SongPlayer.adPlaying
                val pos = SongPlayer.getCurrentPosition()
                val dur = SongPlayer.getDuration()

                if (rpcOn) {
                    DiscordRpcManager.updateTrack(
                        if (title.isBlank()) null
                        else DiscordRpcManager.TrackSnapshot(
                            title = title,
                            artist = artist,
                            album = album,
                            coverUrl = cover,
                            playing = playing,
                            positionMs = pos,
                            durationMs = dur,
                        ),
                    )
                }
                if (scrobbleOn && title.isNotBlank()) {
                    ScrobbleManager.onPlaybackTick(
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = dur,
                        playing = playing,
                    )
                }
                delay(if (playing) 2_000L else 4_000L)
            }
        }
    }
}
