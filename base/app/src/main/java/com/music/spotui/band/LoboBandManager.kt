package com.music.spotui.band

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.FileProvider
import app.lobo.band.BAND_SAMPLE_RATE
import app.lobo.band.BandBeatSnapshot
import app.lobo.band.BandClientMessage
import app.lobo.band.BandClockSync
import app.lobo.band.BandJson
import app.lobo.band.BandLanAudioServer
import app.lobo.band.BandMetronomeEngine
import app.lobo.band.BandMixExporter
import app.lobo.band.BandMixPreset
import app.lobo.band.BandMixState
import app.lobo.band.BandNetworkUtil
import app.lobo.band.BandServerMessage
import app.lobo.band.BandStemSeparator
import app.lobo.band.BandSyncClient
import app.lobo.band.BandSyncClientListener
import app.lobo.band.BandSyncServer
import app.lobo.band.BandSyncState
import app.lobo.band.ClickSound
import app.lobo.band.IemRouting
import app.lobo.band.KeroyokanManifestBuilder
import app.lobo.band.KeroyokanSongRecord
import app.lobo.band.RandomAccessWavReader
import app.lobo.band.SeparationEngine
import app.lobo.band.StemType
import app.lobo.band.Subdivision
import app.lobo.band.TapTempoTracker
import app.lobo.band.TimeSignature
import kotlinx.serialization.encodeToString
import app.myspoti.engine.R
import app.myspoti.host.android.AppLog
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.local.LocalTrack
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.OfflineTrack
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.JamPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * App-wide controller for **Lobo Band** (Metronome + AI Beat Grid + 4-Stem Separation + WAV
 * Export/Import + Synchronized LAN Band Rehearsal with Personal IEM Mixers).
 */
object LoboBandManager {
    enum class BandTabMode {
        KEROYOKAN_WEB,
        OFFLINE_STUDIO,
    }

    enum class SyncConnection {
        IDLE,
        HOSTING,
        CONNECTING,
        CONNECTED,
        ERROR,
    }

    enum class ProcessingStage {
        NONE,
        DECODING,
        ANALYZING_BEATS,
        SEPARATING_STEMS,
        DOWNLOADING_FROM_HOST,
        EXPORTING,
    }

    data class LoadedSong(
        val songId: String,
        val title: String,
        val artist: String,
        val coverUrl: String = "",
        val durationMs: Long = 0L,
        val detectedBpm: Double = 120.0,
        val musicalKey: String = "",
        val hasBeatGrid: Boolean = false,
        val engineUsed: SeparationEngine = SeparationEngine.FAST_DSP,
        val customStemSlots: Set<StemType> = emptySet(),
    )

    data class UiState(
        val bpm: Double = 120.0,
        val timeSignature: TimeSignature = TimeSignature.FOUR_FOUR,
        val subdivision: Subdivision = Subdivision.QUARTER,
        val countInBars: Int = 1,
        val clickSound: ClickSound = ClickSound.WOODBLOCK,
        val accentBeatOne: Boolean = true,
        val beatOffsetMs: Long = 0L,
        val followBeatGrid: Boolean = true,
        val mix: BandMixState = BandMixState(),
        val beat: BandBeatSnapshot = BandBeatSnapshot(),
        val preferredEngine: SeparationEngine = SeparationEngine.FAST_DSP,
        val loadedSong: LoadedSong? = null,
        val stage: ProcessingStage = ProcessingStage.NONE,
        val progress: Float = 0f,
        val statusBanner: String? = null,
        val errorMessage: String? = null,
        val syncConnection: SyncConnection = SyncConnection.IDLE,
        val syncRoom: BandSyncState? = null,
        val syncHostAddress: String = "",
        val syncHostPort: Int = 0,
        val syncToken: String = "",
        val myMemberId: String = "",
        val myRoleLabel: String = "Musician",
        val syncRttMs: Long = 0L,
        val lastExportPath: String? = null,
        val bandTabMode: BandTabMode = BandTabMode.KEROYOKAN_WEB,
        val keroyokanSongs: List<KeroyokanSongRecord> = emptyList(),
        val keroyokanLibraryVersion: Long = 0L,
        val lastReadyKeroyokanSongTitle: String? = null,
    ) {
        val isProcessing: Boolean get() = stage != ProcessingStage.NONE
        val isInBandRoom: Boolean get() = syncConnection == SyncConnection.HOSTING || syncConnection == SyncConnection.CONNECTED
        val isBandHost: Boolean get() = syncConnection == SyncConnection.HOSTING
        val canControlTransport: Boolean get() = !isInBandRoom || isBandHost
    }

    private const val PREFS = "lobo_band_prefs"
    private const val KEY_ROLE = "band_role_label"
    private const val KEY_ENGINE = "band_sep_engine"
    private const val KEY_TAB_MODE = "band_tab_mode"
    private const val SCHEDULE_LEAD_MS = 650L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val tapTracker = TapTempoTracker()
    private val clockSync = BandClockSync()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Emitted whenever a track menu taps "Masukkan ke Lobo Band" so App.kt switches to the Band tab. */
    private val _openBandTabEvents = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val openBandTabEvents: SharedFlow<Unit> = _openBandTabEvents.asSharedFlow()

    private val engine = BandAudioEngine(
        onBeatUpdate = { snap ->
            _state.value = _state.value.copy(beat = snap)
        },
        onTrackEnded = {
            scope.launch {
                if (_state.value.isBandHost) {
                    syncServer?.updateHostState { it.copy(isPlaying = false, positionMs = 0L) }
                }
            }
        },
    )

    @Volatile private var workJob: Job? = null
    @Volatile private var pingJob: Job? = null
    @Volatile private var syncServer: BandSyncServer? = null
    @Volatile private var syncClient: BandSyncClient? = null
    @Volatile private var currentMasterWav: File? = null
    @Volatile private var currentStemMap: MutableMap<StemType, File> = mutableMapOf()
    @Volatile private var lastAppliedRevision: Long = -1L
    @Volatile private var lastDownloadedHostSongId: String = ""

    fun init(context: Context) {
        JamPreferences.init(context)
        BandAiModelManager.refresh(context)
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val role = p.getString(KEY_ROLE, "Musician") ?: "Musician"
        val engName = p.getString(KEY_ENGINE, SeparationEngine.FAST_DSP.name)
        val eng = runCatching { SeparationEngine.valueOf(engName ?: "") }.getOrDefault(SeparationEngine.FAST_DSP)
        val tabName = p.getString(KEY_TAB_MODE, BandTabMode.KEROYOKAN_WEB.name)
        val tabMode = runCatching { BandTabMode.valueOf(tabName ?: "") }.getOrDefault(BandTabMode.KEROYOKAN_WEB)
        val savedKeroyokan = loadKeroyokanIndex(context)
        _state.value = _state.value.copy(
            myMemberId = JamPreferences.memberId,
            myRoleLabel = role,
            bandTabMode = tabMode,
            keroyokanSongs = savedKeroyokan,
            preferredEngine = if (eng == SeparationEngine.AI_ONNX && !BandAiModelManager.state.value.installed) {
                SeparationEngine.FAST_DSP
            } else eng,
        )
    }

    fun setBandTabMode(mode: BandTabMode) {
        if (mode == BandTabMode.KEROYOKAN_WEB && engine.isPlaying) {
            engine.stop()
        }
        Graph.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TAB_MODE, mode.name).apply()
        _state.value = _state.value.copy(bandTabMode = mode)
    }

    fun dismissReadyNotice() {
        _state.value = _state.value.copy(lastReadyKeroyokanSongTitle = null)
    }

    fun findKeroyokanSong(slug: String): KeroyokanSongRecord? =
        _state.value.keroyokanSongs.firstOrNull { it.slug == slug }

    fun removeKeroyokanSong(slug: String) {
        val ctx = Graph.app
        val updated = _state.value.keroyokanSongs.filterNot { it.slug == slug }
        saveKeroyokanIndex(ctx, updated)
        _state.value = _state.value.copy(
            keroyokanSongs = updated,
            keroyokanLibraryVersion = _state.value.keroyokanLibraryVersion + 1L,
        )
    }

    fun requestOpenBandTab() {
        _openBandTabEvents.tryEmit(Unit)
    }

    // ── Song Import / Entry Points ──

    /**
     * Entry point wired into EVERY track's `...` menu ("Masukkan ke Lobo Band").
     * Navigates directly to the Band tab and resolves/imports/separates the song automatically.
     */
    fun sendSongToBand(song: SongsModel) {
        requestOpenBandTab()
        val ctx = Graph.app
        cancelCurrentWork()
        workJob = scope.launch {
            _state.value = _state.value.copy(
                stage = ProcessingStage.DECODING,
                progress = 0.05f,
                errorMessage = null,
                statusBanner = ctx.getString(R.string.band_status_resolving, song.title),
            )
            val resolvedUri = BandAudioDecoder.resolvePlayableAudioUri(song)
            if (resolvedUri == null) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = ctx.getString(R.string.band_err_spotify_drm_only, song.title),
                )
                return@launch
            }
            importAudioInternal(
                context = ctx,
                title = song.title.ifBlank { "Untitled" },
                artist = song.singer,
                coverUrl = song.coverUri,
                uri = resolvedUri,
            )
        }
    }

    fun importOfflineTrack(track: OfflineTrack) {
        val ctx = Graph.app
        val file = OfflineStore.audioFile(track)
        if (!file.isFile) {
            setError(ctx.getString(R.string.band_err_file_missing))
            return
        }
        importAudioUri(
            title = track.title,
            artist = track.artist,
            coverUrl = track.coverUrl,
            uri = Uri.fromFile(file),
        )
    }

    fun importLocalTrack(track: LocalTrack) {
        importAudioUri(
            title = track.title,
            artist = track.artist,
            coverUrl = track.artUri.toString(),
            uri = track.uri,
        )
    }

    fun importAudioUri(title: String, artist: String, coverUrl: String = "", uri: Uri) {
        val ctx = Graph.app
        cancelCurrentWork()
        workJob = scope.launch {
            val resolvedTitle = title.ifBlank { BandAudioDecoder.queryDisplayName(ctx, uri) }
            importAudioInternal(ctx, resolvedTitle, artist, coverUrl, uri)
        }
    }

    private suspend fun importAudioInternal(
        context: Context,
        title: String,
        artist: String,
        coverUrl: String,
        uri: Uri,
    ) {
        try {
            engine.stop()
            val songId = sha1Short("${uri}_${title}_${artist}")
            val workDir = songWorkspace(context, songId)
            workDir.mkdirs()
            val masterWav = File(workDir, "master.wav")

            // 1. Decode to 44.1 kHz stereo WAV
            _state.value = _state.value.copy(
                stage = ProcessingStage.DECODING,
                progress = 0f,
                errorMessage = null,
                statusBanner = context.getString(R.string.band_stage_decoding),
            )
            val decoded = BandAudioDecoder.decodeToStereoWav(
                context = context,
                uri = uri,
                destWav = masterWav,
                onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                isCancelled = { workJob?.isActive == false },
            )
            currentMasterWav = decoded.wavFile

            // 2. Analyze beat grid & BPM using Beat This! AI ONNX
            _state.value = _state.value.copy(
                stage = ProcessingStage.ANALYZING_BEATS,
                progress = 0.2f,
                statusBanner = context.getString(R.string.band_stage_analyzing),
            )
            val beatGrid = BandAudioDecoder.analyzeBeatGrid(
                wavFile = decoded.wavFile,
                isCancelled = { workJob?.isActive == false },
            )

            // 3. Separate 4 stems (DSP offline or HTDemucs AI ONNX)
            val chosenEngine = resolveActiveEngine(context)
            val stemsDir = File(workDir, "stems_${chosenEngine.name.lowercase()}")
            val stems = runStemSeparation(context, decoded.wavFile, stemsDir, chosenEngine)

            // 4. Load into BandAudioEngine & synchronize BPM/beat grid
            applyLoadedSong(
                songId = songId,
                title = title,
                artist = artist,
                coverUrl = coverUrl,
                durationMs = decoded.durationMs,
                beatGrid = beatGrid,
                engineUsed = chosenEngine,
                stems = stems,
                masterWav = decoded.wavFile,
            )
        } catch (_: InterruptedException) {
            _state.value = _state.value.copy(stage = ProcessingStage.NONE, progress = 0f, statusBanner = null)
        } catch (t: Throwable) {
            AppLog.d("lobo-band import failed: ${t.javaClass.simpleName} ${t.message}")
            _state.value = _state.value.copy(
                stage = ProcessingStage.NONE,
                progress = 0f,
                statusBanner = null,
                errorMessage = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    private fun runStemSeparation(
        context: Context,
        masterWav: File,
        stemsDir: File,
        chosenEngine: SeparationEngine,
    ): BandStemSeparator.StemFiles {
        _state.value = _state.value.copy(
            stage = ProcessingStage.SEPARATING_STEMS,
            progress = 0f,
            statusBanner = context.getString(
                if (chosenEngine == SeparationEngine.AI_ONNX) R.string.band_stage_separating_ai
                else R.string.band_stage_separating_dsp,
            ),
        )
        return if (chosenEngine == SeparationEngine.AI_ONNX && BandAiModelManager.modelFile(context).isFile) {
            BandOnnxStemSeparator.separateWithOnnx(
                modelFile = BandAiModelManager.modelFile(context),
                inputWav = masterWav,
                outputDir = stemsDir,
                onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                isCancelled = { workJob?.isActive == false },
            )
        } else {
            BandStemSeparator.separateWavToStems(
                inputWav = masterWav,
                outputDir = stemsDir,
                onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                isCancelled = { workJob?.isActive == false },
            )
        }
    }

    private fun applyLoadedSong(
        songId: String,
        title: String,
        artist: String,
        coverUrl: String,
        durationMs: Long,
        beatGrid: BandAudioDecoder.BeatGridResult?,
        engineUsed: SeparationEngine,
        stems: BandStemSeparator.StemFiles,
        masterWav: File,
    ) {
        currentMasterWav = masterWav
        currentStemMap = stems.asMap().toMutableMap()
        engine.loadStems(stems)

        val detectedBpm = beatGrid?.bpm?.let { (it * 10.0).roundToInt() / 10.0 } ?: _state.value.bpm
        if (beatGrid != null && beatGrid.beatsSec.size >= 4) {
            engine.metronome.setAnalyzedGrid(beatGrid.beatsSec, beatGrid.barStartsSec)
        } else {
            engine.metronome.clearAnalyzedGrid()
        }
        engine.metronome.bpm = detectedBpm

        val loaded = LoadedSong(
            songId = songId,
            title = title,
            artist = artist,
            coverUrl = coverUrl,
            durationMs = durationMs,
            detectedBpm = detectedBpm,
            musicalKey = beatGrid?.let { BandAudioDecoder.formatMusicalKey(it.key) }.orEmpty(),
            hasBeatGrid = beatGrid != null && beatGrid.beatsSec.size >= 4,
            engineUsed = engineUsed,
        )

        // Publish into BS-01 BANDSYNC (band.keroyokan.com) bridge with click stem + 240 peaks!
        val updatedKeroyokan = publishKeroyokanRecord(
            context = Graph.app,
            songId = songId,
            title = title,
            artist = artist,
            bpm = detectedBpm,
            durationMs = durationMs,
            beatGrid = beatGrid,
            stemsDir = stems.drums.parentFile ?: masterWav.parentFile!!,
            masterWav = masterWav,
        )

        _state.value = _state.value.copy(
            bpm = detectedBpm,
            loadedSong = loaded,
            keroyokanSongs = updatedKeroyokan,
            keroyokanLibraryVersion = _state.value.keroyokanLibraryVersion + 1L,
            lastReadyKeroyokanSongTitle = title,
            stage = ProcessingStage.NONE,
            progress = 1f,
            statusBanner = null,
            errorMessage = null,
            beat = engine.metronome.beatSnapshotAt(0L, isPlaying = false),
        )

        // If we are hosting a Band Sync room, expose the WAV for instant LAN transfer to bandmates!
        syncServer?.let { srv ->
            srv.audioServer.setSharedAudio(songId, masterWav)
            srv.updateHostState { s ->
                s.copy(
                    bpm = detectedBpm,
                    songId = songId,
                    songTitle = title,
                    songArtist = artist,
                    songDurationMs = durationMs,
                    hasSharedAudio = true,
                    isPlaying = false,
                    positionMs = 0L,
                    members = s.members.map { if (it.memberId == srv.hostMemberId) it.copy(hasAudio = true) else it },
                )
            }
        }
    }

    /** Re-runs stem separation on the currently loaded song using [newEngine] (Fast DSP or AI ONNX). */
    fun reseparateCurrentSong(newEngine: SeparationEngine) {
        val ctx = Graph.app
        setPreferredEngine(newEngine)
        val master = currentMasterWav ?: return
        val song = _state.value.loadedSong ?: return
        if (newEngine == SeparationEngine.AI_ONNX && !BandAiModelManager.modelFile(ctx).isFile) {
            setError(ctx.getString(R.string.band_err_ai_model_missing))
            return
        }
        cancelCurrentWork()
        workJob = scope.launch {
            try {
                engine.stop()
                val stemsDir = File(songWorkspace(ctx, song.songId), "stems_${newEngine.name.lowercase()}")
                val stems = runStemSeparation(ctx, master, stemsDir, newEngine)
                currentStemMap = stems.asMap().toMutableMap()
                engine.loadStems(stems)
                _state.value = _state.value.copy(
                    loadedSong = song.copy(engineUsed = newEngine, customStemSlots = emptySet()),
                    stage = ProcessingStage.NONE,
                    progress = 1f,
                    statusBanner = null,
                    errorMessage = null,
                )
            } catch (_: InterruptedException) {
                _state.value = _state.value.copy(stage = ProcessingStage.NONE, progress = 0f, statusBanner = null)
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }

    /** Replaces one stem slot with an external audio file (e.g. from Moises / Demucs / DAW). */
    fun importCustomStem(stem: StemType, uri: Uri) {
        val ctx = Graph.app
        cancelCurrentWork()
        workJob = scope.launch {
            try {
                engine.stop()
                _state.value = _state.value.copy(
                    stage = ProcessingStage.DECODING,
                    progress = 0f,
                    errorMessage = null,
                    statusBanner = ctx.getString(R.string.band_stage_decoding),
                )
                val song = _state.value.loadedSong
                val songId = song?.songId ?: "custom_${System.currentTimeMillis()}"
                val dir = File(songWorkspace(ctx, songId), "custom_stems").apply { mkdirs() }
                val dest = File(dir, "${stem.fileBase}.wav")
                val decoded = BandAudioDecoder.decodeToStereoWav(
                    context = ctx,
                    uri = uri,
                    destWav = dest,
                    onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                    isCancelled = { workJob?.isActive == false },
                )
                currentStemMap[stem] = decoded.wavFile
                engine.loadCustomStemMap(currentStemMap)
                val updatedSong = (song ?: LoadedSong(
                    songId = songId,
                    title = BandAudioDecoder.queryDisplayName(ctx, uri),
                    artist = ctx.getString(R.string.band_custom_stems_label),
                    durationMs = decoded.durationMs,
                    detectedBpm = _state.value.bpm,
                )).let {
                    it.copy(
                        durationMs = maxOf(it.durationMs, decoded.durationMs),
                        customStemSlots = it.customStemSlots + stem,
                    )
                }
                _state.value = _state.value.copy(
                    loadedSong = updatedSong,
                    stage = ProcessingStage.NONE,
                    progress = 1f,
                    statusBanner = null,
                    errorMessage = null,
                )
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }

    fun clearLoadedSong() {
        cancelCurrentWork()
        engine.loadStems(null)
        engine.metronome.clearAnalyzedGrid()
        currentMasterWav = null
        currentStemMap.clear()
        _state.value = _state.value.copy(
            loadedSong = null,
            beat = engine.metronome.beatSnapshotAt(0L, isPlaying = false),
            errorMessage = null,
            statusBanner = null,
        )
        syncServer?.let { srv ->
            srv.audioServer.setSharedAudio("", null)
            srv.updateHostState {
                it.copy(songId = "", songTitle = "", songArtist = "", songDurationMs = 0L, hasSharedAudio = false, isPlaying = false, positionMs = 0L)
            }
        }
    }

    fun cancelCurrentWork() {
        workJob?.cancel()
        workJob = null
        if (_state.value.isProcessing) {
            _state.value = _state.value.copy(stage = ProcessingStage.NONE, progress = 0f, statusBanner = null)
        }
    }

    // ── Export WAV Mix / Individual Stems ──

    fun exportMix(includeClick: Boolean, shareAfter: Boolean = true) {
        val ctx = Graph.app
        val song = _state.value.loadedSong ?: return
        if (currentStemMap.isEmpty()) return
        cancelCurrentWork()
        workJob = scope.launch {
            try {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.EXPORTING,
                    progress = 0f,
                    errorMessage = null,
                    statusBanner = ctx.getString(R.string.band_stage_exporting),
                )
                val safeTitle = sanitizeFileName(song.title)
                val suffix = if (includeClick) "mix_click" else "mix"
                val outDir = resolveExportDir(ctx)
                val outFile = File(outDir, "${safeTitle}_${suffix}.wav")
                BandMixExporter.exportMix(
                    stemFiles = currentStemMap.toMap(),
                    mixState = _state.value.mix,
                    outFile = outFile,
                    metronome = engine.metronome,
                    includeClick = includeClick,
                    onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                )
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 1f,
                    statusBanner = null,
                    lastExportPath = outFile.absolutePath,
                )
                showToast(ctx.getString(R.string.band_export_done, outFile.name))
                if (shareAfter) shareWavFile(ctx, outFile)
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }

    fun exportAllStems() {
        val ctx = Graph.app
        val song = _state.value.loadedSong ?: return
        if (currentStemMap.isEmpty()) return
        cancelCurrentWork()
        workJob = scope.launch {
            try {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.EXPORTING,
                    progress = 0f,
                    errorMessage = null,
                    statusBanner = ctx.getString(R.string.band_stage_exporting),
                )
                val safeTitle = sanitizeFileName(song.title)
                val outDir = File(resolveExportDir(ctx), safeTitle).apply { mkdirs() }
                val entries = currentStemMap.entries.toList()
                entries.forEachIndexed { idx, (stem, src) ->
                    if (src.isFile) {
                        src.copyTo(File(outDir, "${safeTitle}_${stem.fileBase}.wav"), overwrite = true)
                    }
                    _state.value = _state.value.copy(progress = (idx + 1).toFloat() / entries.size.coerceAtLeast(1))
                }
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 1f,
                    statusBanner = null,
                    lastExportPath = outDir.absolutePath,
                )
                showToast(ctx.getString(R.string.band_export_stems_done, outDir.name))
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }

    // ── Metronome & Transport Controls ──

    fun togglePlayPause() {
        if (!_state.value.canControlTransport) return
        if (engine.isPlaying) {
            stopPlayback(resetToZero = false)
        } else {
            startPlayback(fromPosMs = engine.currentPositionMs(), withCountIn = engine.currentPositionMs() <= 10L)
        }
    }

    fun restartFromBeginning() {
        if (!_state.value.canControlTransport) return
        startPlayback(fromPosMs = 0L, withCountIn = true)
    }

    private fun startPlayback(fromPosMs: Long, withCountIn: Boolean) {
        // Pause Lobo's normal music player so Band playback never clashes with it.
        main.post { runCatching { SongPlayer.pause(by = "lobo band") } }

        val srv = syncServer
        if (srv != null && _state.value.isBandHost) {
            val startAt = System.currentTimeMillis() + SCHEDULE_LEAD_MS
            srv.updateHostState { s ->
                s.copy(
                    bpm = _state.value.bpm,
                    timeSigNum = _state.value.timeSignature.numerator,
                    timeSigDen = _state.value.timeSignature.denominator,
                    subdivision = _state.value.subdivision,
                    countInBars = if (withCountIn) _state.value.countInBars else 0,
                    accentBeatOne = _state.value.accentBeatOne,
                    beatOffsetMs = _state.value.beatOffsetMs,
                    followBeatGrid = _state.value.followBeatGrid,
                    isPlaying = true,
                    positionMs = fromPosMs,
                    startAtServerMs = startAt,
                )
            }
            engine.start(startPositionMs = fromPosMs, withCountIn = withCountIn, startAtLocalEpochMs = startAt)
        } else {
            engine.start(startPositionMs = fromPosMs, withCountIn = withCountIn, startAtLocalEpochMs = null)
        }
    }

    fun stopPlayback(resetToZero: Boolean = true) {
        if (!_state.value.canControlTransport && engine.isPlaying) return
        val curPos = if (resetToZero) 0L else engine.currentPositionMs()
        engine.stop()
        if (resetToZero) engine.seekToMs(0L)
        syncServer?.updateHostState {
            it.copy(isPlaying = false, positionMs = curPos, startAtServerMs = 0L)
        }
    }

    fun seekToMs(ms: Long) {
        if (!_state.value.canControlTransport) return
        val wasPlaying = engine.isPlaying
        if (wasPlaying && _state.value.isBandHost) {
            startPlayback(fromPosMs = ms, withCountIn = false)
        } else {
            engine.seekToMs(ms)
            syncServer?.updateHostState { it.copy(positionMs = ms) }
        }
    }

    fun setBpm(bpm: Double) {
        if (!_state.value.canControlTransport) return
        val clamped = ((bpm.coerceIn(30.0, 300.0)) * 10.0).roundToInt() / 10.0
        engine.metronome.bpm = clamped
        _state.value = _state.value.copy(bpm = clamped)
        syncServer?.updateHostState { it.copy(bpm = clamped) }
    }

    fun tapTempo() {
        if (!_state.value.canControlTransport) return
        tapTracker.tap(System.currentTimeMillis())?.let { bpm ->
            setBpm(bpm.roundToInt().toDouble())
        }
    }

    fun setTimeSignature(ts: TimeSignature) {
        if (!_state.value.canControlTransport) return
        engine.metronome.timeSignature = ts
        _state.value = _state.value.copy(timeSignature = ts)
        syncServer?.updateHostState { it.copy(timeSigNum = ts.numerator, timeSigDen = ts.denominator) }
    }

    fun setSubdivision(sub: Subdivision) {
        if (!_state.value.canControlTransport) return
        engine.metronome.subdivision = sub
        _state.value = _state.value.copy(subdivision = sub)
        syncServer?.updateHostState { it.copy(subdivision = sub) }
    }

    fun setCountInBars(bars: Int) {
        if (!_state.value.canControlTransport) return
        val b = bars.coerceIn(0, 2)
        engine.metronome.countInBars = b
        _state.value = _state.value.copy(countInBars = b)
        syncServer?.updateHostState { it.copy(countInBars = b) }
    }

    fun setClickSound(sound: ClickSound) {
        // Click timbre is personal per musician (drummer may prefer Rimshot, singer Woodblock)!
        engine.metronome.clickSound = sound
        _state.value = _state.value.copy(clickSound = sound)
    }

    fun setAccentBeatOne(on: Boolean) {
        engine.metronome.accentBeatOne = on
        _state.value = _state.value.copy(accentBeatOne = on)
        if (_state.value.isBandHost) syncServer?.updateHostState { it.copy(accentBeatOne = on) }
    }

    fun setBeatOffsetMs(offsetMs: Long) {
        val clamped = offsetMs.coerceIn(-250L, 250L)
        engine.metronome.beatOffsetMs = clamped
        _state.value = _state.value.copy(beatOffsetMs = clamped)
        if (_state.value.isBandHost) syncServer?.updateHostState { it.copy(beatOffsetMs = clamped) }
    }

    fun setFollowBeatGrid(on: Boolean) {
        engine.metronome.followBeatGrid = on
        _state.value = _state.value.copy(followBeatGrid = on)
        if (_state.value.isBandHost) syncServer?.updateHostState { it.copy(followBeatGrid = on) }
    }

    // ── Personal IEM Mixer Controls (Always independent per band member!) ──

    fun setStemGain(stem: StemType, gain: Float) {
        updateMix { it.withStemGain(stem, gain) }
    }

    fun toggleStemMute(stem: StemType) {
        updateMix { it.toggleMute(stem) }
    }

    fun toggleStemSolo(stem: StemType) {
        updateMix { it.toggleSolo(stem) }
    }

    fun setClickGain(gain: Float) {
        updateMix { it.copy(click = gain.coerceIn(0f, 1.5f), clickMuted = false) }
    }

    fun toggleClickMute() {
        updateMix { it.copy(clickMuted = !it.clickMuted) }
    }

    fun setMasterVolume(vol: Float) {
        updateMix { it.copy(masterVolume = vol.coerceIn(0f, 1.5f)) }
    }

    fun setIemRouting(routing: IemRouting) {
        updateMix { it.copy(iemRouting = routing) }
    }

    fun applyMixPreset(preset: BandMixPreset) {
        updateMix { it.applyPreset(preset) }
    }

    private fun updateMix(transform: (BandMixState) -> BandMixState) {
        val next = transform(_state.value.mix)
        engine.mixState = next
        _state.value = _state.value.copy(mix = next)
    }

    fun setPreferredEngine(eng: SeparationEngine) {
        val ctx = Graph.app
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ENGINE, eng.name).apply()
        _state.value = _state.value.copy(preferredEngine = eng)
    }

    fun setMyRoleLabel(role: String) {
        val cleaned = role.trim().ifBlank { "Musician" }.take(24)
        Graph.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ROLE, cleaned).apply()
        _state.value = _state.value.copy(myRoleLabel = cleaned)
        syncClient?.send(BandClientMessage(type = BandClientMessage.MEMBER_STATUS, roleLabel = cleaned))
    }

    // ── Band Sync (Zero-Server LAN Rehearsal Room) ──

    fun hostBandRoom(roomName: String, displayName: String, roleLabel: String) {
        val ctx = Graph.app
        leaveBandRoom()
        setMyRoleLabel(roleLabel)
        if (displayName.isNotBlank()) JamPreferences.setDisplayName(ctx, displayName)

        scope.launch {
            try {
                val code = BandNetworkUtil.generateRoomCode()
                val name = roomName.trim().ifBlank { "${JamPreferences.displayName}'s Band" }
                val srv = BandSyncServer(
                    roomCode = code,
                    roomName = name,
                    hostMemberId = JamPreferences.memberId,
                    hostName = JamPreferences.displayName,
                    hostRoleLabel = _state.value.myRoleLabel,
                    onStateChanged = { room ->
                        _state.value = _state.value.copy(syncRoom = room)
                    },
                )
                syncServer = srv

                // Sync current Band settings & loaded song immediately into the room state
                val song = _state.value.loadedSong
                val wav = currentMasterWav
                if (song != null && wav != null && wav.isFile) {
                    srv.audioServer.setSharedAudio(song.songId, wav)
                }
                val initial = srv.updateHostState { s ->
                    s.copy(
                        bpm = _state.value.bpm,
                        timeSigNum = _state.value.timeSignature.numerator,
                        timeSigDen = _state.value.timeSignature.denominator,
                        subdivision = _state.value.subdivision,
                        countInBars = _state.value.countInBars,
                        accentBeatOne = _state.value.accentBeatOne,
                        beatOffsetMs = _state.value.beatOffsetMs,
                        followBeatGrid = _state.value.followBeatGrid,
                        songId = song?.songId.orEmpty(),
                        songTitle = song?.title.orEmpty(),
                        songArtist = song?.artist.orEmpty(),
                        songDurationMs = song?.durationMs ?: 0L,
                        hasSharedAudio = song != null && wav?.isFile == true,
                        members = s.members.map {
                            if (it.memberId == srv.hostMemberId) it.copy(hasAudio = song != null && wav?.isFile == true) else it
                        },
                    )
                }

                BandLanDiscovery.advertise(ctx, code, name, JamPreferences.displayName, srv.port, srv.token)
                _state.value = _state.value.copy(
                    syncConnection = SyncConnection.HOSTING,
                    syncRoom = initial,
                    syncHostAddress = srv.address,
                    syncHostPort = srv.port,
                    syncToken = srv.token,
                    errorMessage = null,
                )
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    syncConnection = SyncConnection.ERROR,
                    errorMessage = t.message ?: ctx.getString(R.string.band_err_lan_host),
                )
            }
        }
    }

    fun joinBandRoom(host: String, port: Int, token: String, displayName: String, roleLabel: String) {
        val ctx = Graph.app
        leaveBandRoom()
        setMyRoleLabel(roleLabel)
        if (displayName.isNotBlank()) JamPreferences.setDisplayName(ctx, displayName)

        clockSync.reset()
        lastAppliedRevision = -1L
        lastDownloadedHostSongId = ""
        _state.value = _state.value.copy(
            syncConnection = SyncConnection.CONNECTING,
            syncHostAddress = host,
            syncHostPort = port,
            syncToken = token,
            errorMessage = null,
        )

        val client = BandSyncClient(
            host = host,
            port = port,
            listener = object : BandSyncClientListener {
                override fun onConnected() {
                    val hello = BandClientMessage(
                        type = BandClientMessage.HELLO,
                        memberId = JamPreferences.memberId,
                        name = JamPreferences.displayName,
                        roleLabel = _state.value.myRoleLabel,
                        token = token,
                        hasAudio = _state.value.loadedSong != null,
                    )
                    syncClient?.send(hello)
                    startPingLoop()
                }

                override fun onMessage(message: BandServerMessage) {
                    when (message.type) {
                        BandServerMessage.PONG -> {
                            val sent = message.clientSentMs ?: return
                            val srvRecv = message.serverRecvMs ?: return
                            val srvSent = message.serverSentMs ?: return
                            clockSync.recordPong(sent, srvRecv, srvSent)
                            _state.value = _state.value.copy(syncRttMs = clockSync.bestRttMs)
                        }
                        BandServerMessage.WELCOME, BandServerMessage.STATE -> {
                            val room = message.room ?: return
                            _state.value = _state.value.copy(
                                syncConnection = SyncConnection.CONNECTED,
                                syncRoom = room,
                                errorMessage = null,
                            )
                            applyRemoteBandState(ctx, host, token, room)
                        }
                        BandServerMessage.ROOM_CLOSED -> {
                            leaveBandRoom()
                            setError(message.message ?: ctx.getString(R.string.band_room_closed))
                        }
                        BandServerMessage.ERROR -> {
                            setError(message.message ?: "Band sync error")
                        }
                    }
                }

                override fun onDisconnected(reason: String) {
                    if (_state.value.syncConnection != SyncConnection.IDLE) {
                        engine.stop()
                        pingJob?.cancel()
                        _state.value = _state.value.copy(
                            syncConnection = SyncConnection.ERROR,
                            syncRoom = null,
                            errorMessage = reason,
                        )
                    }
                }
            },
        )
        syncClient = client
        client.connect()
    }

    fun leaveBandRoom() {
        pingJob?.cancel()
        pingJob = null
        BandLanDiscovery.stopAdvertising()
        syncClient?.let { c ->
            runCatching { c.send(BandClientMessage(type = BandClientMessage.LEAVE)) }
            c.close()
        }
        syncClient = null
        syncServer?.close()
        syncServer = null
        clockSync.reset()
        lastAppliedRevision = -1L
        lastDownloadedHostSongId = ""
        _state.value = _state.value.copy(
            syncConnection = SyncConnection.IDLE,
            syncRoom = null,
            syncHostAddress = "",
            syncHostPort = 0,
            syncToken = "",
            syncRttMs = 0L,
        )
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            // Burst 5 rapid NTP pings immediately to lock sub-5ms LAN clock offset!
            repeat(5) {
                if (!isActive) return@launch
                syncClient?.send(BandClientMessage(type = BandClientMessage.PING, clientSentMs = System.currentTimeMillis()))
                delay(120)
            }
            while (isActive && syncClient != null) {
                delay(2_500)
                syncClient?.send(BandClientMessage(type = BandClientMessage.PING, clientSentMs = System.currentTimeMillis()))
            }
        }
    }

    private fun applyRemoteBandState(context: Context, host: String, token: String, room: BandSyncState) {
        if (room.revision == lastAppliedRevision && engine.isPlaying == room.isPlaying) return
        lastAppliedRevision = room.revision

        // Update metronome parameters to mirror Band Leader
        engine.metronome.bpm = room.bpm
        engine.metronome.timeSignature = room.timeSignature
        engine.metronome.subdivision = room.subdivision
        engine.metronome.countInBars = room.countInBars
        engine.metronome.accentBeatOne = room.accentBeatOne
        engine.metronome.beatOffsetMs = room.beatOffsetMs
        engine.metronome.followBeatGrid = room.followBeatGrid
        _state.value = _state.value.copy(
            bpm = room.bpm,
            timeSignature = room.timeSignature,
            subdivision = room.subdivision,
            countInBars = room.countInBars,
            accentBeatOne = room.accentBeatOne,
            beatOffsetMs = room.beatOffsetMs,
            followBeatGrid = room.followBeatGrid,
        )

        // If Band Leader shared a song we don't have yet, pull it cleanly over local LAN Wi-Fi!
        if (room.hasSharedAudio && room.songId.isNotBlank() &&
            _state.value.loadedSong?.songId != room.songId &&
            lastDownloadedHostSongId != room.songId &&
            room.audioTransferPort > 0
        ) {
            lastDownloadedHostSongId = room.songId
            pullSharedSongFromHost(context, host, room.audioTransferPort, token, room)
        }

        // Apply play / pause / scheduled millisecond start
        if (room.isPlaying) {
            main.post { runCatching { SongPlayer.pause(by = "lobo band") } }
            val localStartEpochMs = if (room.startAtServerMs > 0L) {
                room.startAtServerMs - clockSync.offsetMs
            } else {
                System.currentTimeMillis()
            }
            engine.start(
                startPositionMs = room.positionMs,
                withCountIn = room.positionMs <= 10L && room.countInBars > 0,
                startAtLocalEpochMs = localStartEpochMs,
            )
        } else {
            if (engine.isPlaying) engine.stop()
            engine.seekToMs(room.positionMs)
        }
    }

    private fun pullSharedSongFromHost(
        context: Context,
        host: String,
        audioPort: Int,
        token: String,
        room: BandSyncState,
    ) {
        workJob?.cancel()
        workJob = scope.launch {
            try {
                val workDir = songWorkspace(context, room.songId).apply { mkdirs() }
                val destWav = File(workDir, "master.wav")
                _state.value = _state.value.copy(
                    stage = ProcessingStage.DOWNLOADING_FROM_HOST,
                    progress = 0f,
                    statusBanner = context.getString(R.string.band_stage_downloading_host, room.songTitle),
                )
                val ok = BandLanAudioServer.downloadFromHost(
                    host = host,
                    port = audioPort,
                    token = token,
                    songId = room.songId,
                    destFile = destWav,
                    onProgress = { p -> _state.value = _state.value.copy(progress = p) },
                    isCancelled = { workJob?.isActive == false },
                )
                if (!ok) {
                    _state.value = _state.value.copy(stage = ProcessingStage.NONE, progress = 0f, statusBanner = null)
                    return@launch
                }

                // Analyze beats & separate stems locally so this musician gets independent IEM faders!
                _state.value = _state.value.copy(
                    stage = ProcessingStage.ANALYZING_BEATS,
                    progress = 0.2f,
                    statusBanner = context.getString(R.string.band_stage_analyzing),
                )
                val grid = BandAudioDecoder.analyzeBeatGrid(destWav) { workJob?.isActive == false }
                val chosenEngine = resolveActiveEngine(context)
                val stemsDir = File(workDir, "stems_${chosenEngine.name.lowercase()}")
                val stems = runStemSeparation(context, destWav, stemsDir, chosenEngine)

                currentMasterWav = destWav
                currentStemMap = stems.asMap().toMutableMap()
                engine.loadStems(stems)
                if (grid != null && grid.beatsSec.size >= 4) {
                    engine.metronome.setAnalyzedGrid(grid.beatsSec, grid.barStartsSec)
                }

                _state.value = _state.value.copy(
                    loadedSong = LoadedSong(
                        songId = room.songId,
                        title = room.songTitle.ifBlank { "Band Track" },
                        artist = room.songArtist,
                        durationMs = room.songDurationMs,
                        detectedBpm = room.bpm,
                        musicalKey = grid?.let { BandAudioDecoder.formatMusicalKey(it.key) }.orEmpty(),
                        hasBeatGrid = grid != null && grid.beatsSec.size >= 4,
                        engineUsed = chosenEngine,
                    ),
                    stage = ProcessingStage.NONE,
                    progress = 1f,
                    statusBanner = null,
                )
                syncClient?.send(BandClientMessage(type = BandClientMessage.MEMBER_STATUS, hasAudio = true))

                // If the band is already playing right now, catch up immediately to the synchronized clock!
                val live = _state.value.syncRoom
                if (live != null && live.isPlaying) {
                    val localStart = live.startAtServerMs - clockSync.offsetMs
                    engine.start(
                        startPositionMs = live.positionMs,
                        withCountIn = false,
                        startAtLocalEpochMs = localStart,
                    )
                }
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    stage = ProcessingStage.NONE,
                    progress = 0f,
                    statusBanner = null,
                    errorMessage = t.message,
                )
            }
        }
    }

    // ── Helpers ──

    private fun resolveActiveEngine(context: Context): SeparationEngine {
        val pref = _state.value.preferredEngine
        return if (pref == SeparationEngine.AI_ONNX && BandAiModelManager.modelFile(context).isFile) {
            SeparationEngine.AI_ONNX
        } else {
            SeparationEngine.FAST_DSP
        }
    }

    private fun songWorkspace(context: Context, songId: String): File {
        val root = File(context.filesDir, "band/songs").apply { mkdirs() }
        // Keep workspace clean: keep at most 8 most-recently used songs for BS-01 BANDSYNC track bank.
        val existing = root.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (existing.size > 8) {
            existing.drop(8).forEach { old ->
                if (old.name != songId) runCatching { old.deleteRecursively() }
            }
        }
        return File(root, songId)
    }

    private fun keroyokanIndexFile(context: Context): File =
        File(File(context.filesDir, "band").apply { mkdirs() }, "keroyokan_index.json")

    private fun loadKeroyokanIndex(context: Context): List<KeroyokanSongRecord> {
        val f = keroyokanIndexFile(context)
        if (!f.isFile) return emptyList()
        return runCatching {
            val raw = f.readText()
            BandJson.decodeFromString<List<KeroyokanSongRecord>>(raw).filter { rec ->
                File(rec.stemsDirPath).isDirectory && File(rec.stemsDirPath, "drums.wav").isFile
            }
        }.getOrDefault(emptyList())
    }

    private fun saveKeroyokanIndex(context: Context, list: List<KeroyokanSongRecord>) {
        runCatching {
            keroyokanIndexFile(context).writeText(BandJson.encodeToString(list))
        }
    }

    private fun publishKeroyokanRecord(
        context: Context,
        songId: String,
        title: String,
        artist: String,
        bpm: Double,
        durationMs: Long,
        beatGrid: BandAudioDecoder.BeatGridResult?,
        stemsDir: File,
        masterWav: File,
    ): List<KeroyokanSongRecord> {
        val info = runCatching { RandomAccessWavReader.parseHeader(masterWav) }.getOrNull()
        val sr = info?.sampleRate ?: BAND_SAMPLE_RATE
        val totalFrames = info?.totalFrames ?: ((durationMs * sr) / 1000L).coerceAtLeast(sr.toLong())
        val durationSec = totalFrames.toDouble() / sr.toDouble()

        // Render dedicated sample-accurate click stem locked to Beat This! grid for BS-01 BANDSYNC CLK channel
        runCatching {
            val clickMetro = BandMetronomeEngine(sr).apply {
                this.bpm = bpm
                this.timeSignature = _state.value.timeSignature
                this.accentBeatOne = true
                this.clickSound = _state.value.clickSound
                if (beatGrid != null && beatGrid.beatsSec.size >= 4) {
                    setAnalyzedGrid(beatGrid.beatsSec, beatGrid.barStartsSec)
                    followBeatGrid = true
                }
            }
            KeroyokanManifestBuilder.renderClickStemWav(clickMetro, totalFrames, File(stemsDir, "click.wav"), sr)
        }

        val peaks = runCatching { KeroyokanManifestBuilder.computeWaveformPeaks(masterWav, 240) }.getOrDefault(emptyList())
        val slug = KeroyokanManifestBuilder.slugFor(songId)
        val iso = java.time.Instant.now().toString()
        val rec = KeroyokanSongRecord(
            songId = songId,
            slug = slug,
            title = title,
            artist = artist,
            bpm = bpm,
            meter = _state.value.timeSignature.label,
            beatsPerBar = _state.value.timeSignature.numerator,
            durationSec = durationSec,
            sampleRate = sr,
            beats = beatGrid?.beatsSec?.toList().orEmpty(),
            downbeats = beatGrid?.barStartsSec?.toList().orEmpty(),
            peaks = peaks,
            updatedAtIso = iso,
            stemsDirPath = stemsDir.absolutePath,
        )
        val next = (listOf(rec) + _state.value.keroyokanSongs.filterNot { it.slug == slug }).take(8)
        saveKeroyokanIndex(context, next)
        return next
    }

    @Suppress("DEPRECATION")
    private fun resolveExportDir(context: Context): File {
        val pub = File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Lobo"), "Band")
        return if (runCatching { pub.mkdirs(); pub.canWrite() }.getOrDefault(false)) {
            pub
        } else {
            File(context.filesDir, "band/exports").apply { mkdirs() }
        }
    }

    private fun shareWavFile(context: Context, file: File) {
        main.post {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/wav"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun showToast(msg: String) {
        main.post { Toast.makeText(Graph.app, msg, Toast.LENGTH_LONG).show() }
    }

    private fun setError(msg: String?) {
        _state.value = _state.value.copy(errorMessage = msg)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').take(48).ifBlank { "lobo_band" }

    private fun sha1Short(input: String): String =
        MessageDigest.getInstance("SHA-1").digest(input.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}
