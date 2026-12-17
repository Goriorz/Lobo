package com.music.spotui.jam

import app.lobo.jam.JamTrack
import app.myspoti.api.account.AccountProviders
import app.myspoti.catalog.ItemUri
import app.myspoti.catalog.Match
import app.myspoti.extensions.TrackInfo
import app.myspoti.host.android.AppLog
import app.myspoti.host.android.MyspotiRuntime
import app.myspoti.ytmusic.Ytm
import com.music.spotui.data.catalog.CatalogRuntime
import com.music.spotui.data.catalog.MetadataOrder
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.AccountProviderPref
import com.music.spotui.data.preferences.YtmAudioSourcePref
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.di.YtmRuntime
import com.music.spotui.extensions.Extensions
import com.music.spotui.extensions.YtmAudioMatch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Cross-source track converter & matcher for Lobo Jam.
 *
 * Bridges participants using different playback providers (Spotify, YouTube Music, or third-party
 * audio extensions) via direct IDs, ISRC lookup, and strict title/artist/duration matching.
 */
object JamTrackResolver {
    data class ResolvedPlayable(
        val playUri: String,
        val song: SongsModel,
    )

    private val cache = object : LinkedHashMap<String, ResolvedPlayable>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedPlayable>?) = size > 256
    }

    /** Human-readable label shown on this user's participant chip inside a Jam room. */
    fun currentSourceLabel(): String = when {
        YtmRuntime.chosen && YtmRuntime.signedIn -> "YT Music"
        Extensions.hasExtensionAudioSource() -> "Extensions"
        AccountProviderPref.id == AccountProviders.SPOTIFY && CatalogRuntime.signedIn() -> "Spotify"
        YtmAudioSourcePref.on && YtmRuntime.signedIn -> "YT Music"
        AccountProviderPref.id == AccountProviders.NONE -> "Extensions"
        else -> "Lobo"
    }

    private fun modeKey(): String =
        "${AccountProviderPref.id}|sp:${CatalogRuntime.signedIn()}|ytm:${YtmRuntime.signedIn}|ext:${Extensions.hasAudioSource()}"

    /** Converts any app [SongsModel] into a cross-source [JamTrack]. */
    fun fromSong(
        song: SongsModel,
        addedById: String = JamPreferences.memberId,
        addedByName: String = JamPreferences.displayName,
    ): JamTrack {
        val rawUri = song.url.removePrefix(CatalogRuntime.PLAY_PREFIX)
        val ytmId = when {
            rawUri.startsWith("ytmusic:track:") -> rawUri.removePrefix("ytmusic:track:")
            song.url.startsWith("ytmusic:track:") -> song.url.removePrefix("ytmusic:track:")
            else -> ""
        }
        val spId = song.spotifyTrackId.ifBlank {
            if (rawUri.startsWith("spotify:track:")) rawUri.removePrefix("spotify:track:") else ""
        }
        val sourceUri = when {
            spId.isNotBlank() -> "spotify:track:$spId"
            ytmId.isNotBlank() -> "ytmusic:track:$ytmId"
            else -> rawUri
        }
        return JamTrack(
            id = "",
            title = song.title,
            artist = song.singer,
            album = song.album,
            coverUrl = song.coverUri,
            durationMs = song.durationMs.toLong().coerceAtLeast(0L),
            spotifyId = spId,
            ytmVideoId = ytmId,
            sourceUri = sourceUri,
            addedById = addedById,
            addedByName = addedByName,
            addedAtMs = System.currentTimeMillis(),
            explicit = song.explicit,
        )
    }

    /** Captures whatever is currently playing on this device into a [JamTrack]. */
    fun captureCurrentTrack(
        addedById: String = JamPreferences.memberId,
        addedByName: String = JamPreferences.displayName,
    ): JamTrack? {
        val np = SongPlayer.nowPlaying.value
        val cur = Graph.currentSongState
        val queuedCur = SongPlayer.engineQueue.value.current
        val title = cur.title.value.ifBlank { queuedCur?.title.orEmpty() }
        if (title.isBlank()) return null
        val artist = cur.singer.value.ifBlank { queuedCur?.singer.orEmpty() }
        val album = cur.album.value.ifBlank { queuedCur?.album.orEmpty() }
        val cover = cur.coverUri.value.ifBlank { queuedCur?.coverUri.orEmpty() }
        val uri = np.uri.ifBlank { queuedCur?.url.orEmpty() }.removePrefix(CatalogRuntime.PLAY_PREFIX)
        val spId = SongPlayer.currentTrackId.ifBlank {
            queuedCur?.spotifyTrackId.orEmpty().ifBlank {
                if (uri.startsWith("spotify:track:")) uri.removePrefix("spotify:track:") else ""
            }
        }
        val ytmId = if (uri.startsWith("ytmusic:track:")) uri.removePrefix("ytmusic:track:") else ""
        val dur = SongPlayer.getDuration().takeIf { it > 0L } ?: queuedCur?.durationMs?.toLong() ?: 0L
        return JamTrack(
            id = "",
            title = title,
            artist = artist,
            album = album,
            coverUrl = cover,
            durationMs = dur,
            spotifyId = spId,
            ytmVideoId = ytmId,
            sourceUri = uri,
            addedById = addedById,
            addedByName = addedByName,
            addedAtMs = System.currentTimeMillis(),
            explicit = np.explicit || queuedCur?.explicit == true,
        )
    }

    /** Enriches a [JamTrack] with its ISRC from the metadata catalog (best-effort, bounded timeout). */
    suspend fun enrichIsrc(track: JamTrack): JamTrack {
        if (track.isrc.isNotBlank()) return track
        val lookupUri = when {
            track.spotifyId.isNotBlank() -> "spotify:track:${track.spotifyId}"
            track.sourceUri.contains(":track:") -> track.sourceUri
            else -> return track
        }
        val isrc = runCatching {
            withTimeoutOrNull(2_500L) { CatalogRuntime.chain().isrc(lookupUri) }
        }.getOrNull()?.trim().orEmpty()
        return if (isrc.isNotBlank()) track.copy(isrc = isrc) else track
    }

    /**
     * Resolves a remote [JamTrack] into a playable URI + [SongsModel] for this device's active
     * provider setup (YouTube Music, Spotify, or audio extensions).
     */
    suspend fun resolvePlayable(track: JamTrack): ResolvedPlayable? {
        val cacheKey = "${track.recordingKey()}|${modeKey()}"
        synchronized(cache) { cache[cacheKey] }?.let { return it }

        val resolved = when {
            YtmRuntime.chosen -> resolveForYtm(track) ?: resolveViaSpotifyOrExtensions(track)
            CatalogRuntime.signedIn() -> resolveViaSpotifyOrExtensions(track) ?: resolveForYtm(track)
            else -> resolveForAccountlessExtensions(track)
        }
        if (resolved != null) {
            synchronized(cache) { cache[cacheKey] = resolved }
        }
        return resolved
    }

    private suspend fun resolveForYtm(track: JamTrack): ResolvedPlayable? {
        if (track.ytmVideoId.isNotBlank() && Ytm.isVideoId(track.ytmVideoId)) {
            val uri = "ytmusic:track:${track.ytmVideoId}"
            return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = track.spotifyId))
        }
        if (!YtmRuntime.signedIn && !YtmRuntime.available) return null

        // 1) Try catalog chain's YTM counterpart (uses ISRC or Match.SURE).
        val catalogHit = runCatching {
            withTimeoutOrNull(5_000L) {
                CatalogRuntime.chain().counterpartOn(
                    id = Ytm.PROVIDER,
                    title = track.title,
                    artist = primaryArtist(track.artist),
                    durationMs = track.durationMs,
                    isrc = track.isrc.ifBlank { null },
                )
            }
        }.getOrNull()
        catalogHit?.track?.uri?.takeIf { it.startsWith("ytmusic:track:") }?.let { ytmUri ->
            AppLog.d("lobo-jam resolve: matched '${track.title}' on YTM via catalog -> $ytmUri")
            return ResolvedPlayable(ytmUri, syntheticSong(track, url = ytmUri, spotifyId = track.spotifyId))
        }

        // 2) Direct search via signed-in YTM metadata + YtmAudioMatch gate (plus relaxed fallback).
        if (YtmRuntime.signedIn && track.title.isNotBlank()) {
            val query = listOf(track.title, primaryArtist(track.artist)).filter { it.isNotBlank() }.joinToString(" ")
            val candidates = runCatching {
                withTimeoutOrNull(6_000L) { YtmRuntime.account.metadata.tracks(query, 0, 12).items }
            }.getOrNull().orEmpty()
            val primary = primaryArtist(track.artist)
            val info = TrackInfo(
                id = track.spotifyId,
                uri = track.sourceUri,
                title = track.title,
                artist = primary,
                artists = track.artist.split(',').map { it.trim() }.filter { it.isNotBlank() },
                album = track.album,
                durationMs = track.durationMs,
                isrc = track.isrc.ifBlank { null },
                cover = track.coverUrl.ifBlank { null },
                kind = "track",
            )
            val chosen = YtmAudioMatch.choose(info, candidates) ?: relaxedBestMatch(track, candidates)
            val ytmUri = chosen?.uri?.takeIf { it.startsWith("ytmusic:track:") }
            if (ytmUri != null) {
                AppLog.d("lobo-jam resolve: matched '${track.title}' on YTM -> $ytmUri")
                return ResolvedPlayable(ytmUri, syntheticSong(track, url = ytmUri, spotifyId = track.spotifyId))
            }
        }
        return null
    }

    private suspend fun resolveViaSpotifyOrExtensions(track: JamTrack): ResolvedPlayable? {
        if (track.spotifyId.isNotBlank()) {
            val uri = "spotify:track:${track.spotifyId}"
            return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = track.spotifyId))
        }
        if (track.sourceUri.startsWith("spotify:track:")) {
            val id = track.sourceUri.removePrefix("spotify:track:")
            if (id.isNotBlank()) {
                return ResolvedPlayable(track.sourceUri, syntheticSong(track, url = track.sourceUri, spotifyId = id))
            }
        }

        // Resolve via Spotify counterpart (ISRC first, else Match.SURE).
        val hit = runCatching {
            withTimeoutOrNull(6_000L) {
                CatalogRuntime.chain().counterpartOn(
                    id = MetadataOrder.SPOTIFY,
                    title = track.title,
                    artist = primaryArtist(track.artist),
                    durationMs = track.durationMs,
                    isrc = track.isrc.ifBlank { null },
                )
            }
        }.getOrNull()
        hit?.track?.uri?.let { spUri ->
            val id = runCatching { ItemUri.parse(spUri).id }.getOrDefault(spUri.removePrefix("spotify:track:"))
            if (id.isNotBlank()) {
                AppLog.d("lobo-jam resolve: matched '${track.title}' on Spotify -> $id")
                return ResolvedPlayable("spotify:track:$id", syntheticSong(track, url = "spotify:track:$id", spotifyId = id))
            }
        }

        // Direct signed-in Spotify search fallback.
        if (CatalogRuntime.signedIn() && track.title.isNotBlank()) {
            val query = listOf(track.title, primaryArtist(track.artist)).filter { it.isNotBlank() }.joinToString(" ")
            val candidates = runCatching {
                withTimeoutOrNull(6_000L) { MyspotiRuntime.spotify.search.tracks(query, 0, 10).items }
            }.getOrNull().orEmpty()
            val best = relaxedBestMatch(track, candidates)
            if (best != null && best.uri.startsWith("spotify:track:")) {
                val id = best.uri.removePrefix("spotify:track:")
                AppLog.d("lobo-jam resolve: matched '${track.title}' via Spotify search -> $id")
                return ResolvedPlayable(best.uri, syntheticSong(track, url = best.uri, spotifyId = id))
            }
        }
        return null
    }

    private suspend fun resolveForAccountlessExtensions(track: JamTrack): ResolvedPlayable? {
        // Extensions can route Spotify IDs directly through ExtensionAudio even without Spotify login!
        if (track.spotifyId.isNotBlank() && Extensions.hasAudioSource()) {
            val uri = "spotify:track:${track.spotifyId}"
            return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = track.spotifyId))
        }
        // YTM audio source or YTM extensions.
        if (track.ytmVideoId.isNotBlank() && (YtmRuntime.available || Extensions.hasExtensionAudioSource())) {
            val uri = "ytmusic:track:${track.ytmVideoId}"
            return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = track.spotifyId))
        }
        // Try general catalog resolution (Deezer / MusicBrainz / Apple / YTM / Spotify).
        val hit = runCatching {
            withTimeoutOrNull(6_000L) {
                CatalogRuntime.chain().resolve(
                    title = track.title,
                    artist = primaryArtist(track.artist),
                    durationMs = track.durationMs,
                    isrc = track.isrc.ifBlank { null },
                )
            }
        }.getOrNull()
        if (hit != null) {
            val uri = hit.track.uri
            if (uri.startsWith("spotify:track:")) {
                val id = uri.removePrefix("spotify:track:")
                return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = id))
            }
            if (uri.startsWith("ytmusic:track:")) {
                return ResolvedPlayable(uri, syntheticSong(track, url = uri, spotifyId = track.spotifyId))
            }
            val catalogUrl = CatalogRuntime.PLAY_PREFIX + uri
            return ResolvedPlayable(catalogUrl, syntheticSong(track, url = catalogUrl, spotifyId = track.spotifyId))
        }
        return resolveForYtm(track) ?: resolveViaSpotifyOrExtensions(track)
    }

    private fun relaxedBestMatch(wanted: JamTrack, candidates: List<app.myspoti.api.Track>): app.myspoti.api.Track? {
        if (candidates.isEmpty()) return null
        val artist = primaryArtist(wanted.artist)
        val playable = candidates.filter { it.playable }
        val pool = playable.ifEmpty { candidates }
        // First try strict Match.score when duration is known.
        if (wanted.durationMs > 0L) {
            val scored = pool.map { it to Match.score(wanted.title, artist, wanted.durationMs, it) }
                .filter { it.second >= Match.SURE }
                .maxByOrNull { it.second }?.first
            if (scored != null) return scored
        }
        // Secondary fallback: normalized title match + artist fit >= 0.6 + reasonable duration proximity.
        val wantedTitle = Match.title(wanted.title)
        return pool.firstOrNull { candidate ->
            val titleClose = Match.title(candidate.name) == wantedTitle ||
                Match.title(candidate.name).contains(wantedTitle) ||
                wantedTitle.contains(Match.title(candidate.name))
            val artistOk = artist.isBlank() || Match.artistFit(artist, candidate.artists.map { it.name }) >= 0.6
            val durationOk = wanted.durationMs <= 0L || candidate.durationMs <= 0L ||
                abs(wanted.durationMs - candidate.durationMs) <= 25_000L
            titleClose && artistOk && durationOk
        }
    }

    private fun primaryArtist(artist: String): String =
        artist.substringBefore(',').substringBefore('&').trim()

    private fun syntheticSong(track: JamTrack, url: String, spotifyId: String): SongsModel = SongsModel(
        id = url.hashCode(),
        title = track.title,
        album = track.album,
        singer = track.artist,
        coverUri = track.coverUrl,
        url = url,
        spotifyTrackId = spotifyId,
        explicit = track.explicit,
        durationMs = track.durationMs.toInt().coerceAtLeast(0),
    )
}
