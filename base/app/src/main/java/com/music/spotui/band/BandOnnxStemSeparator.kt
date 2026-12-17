package com.music.spotui.band

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.net.Uri
import app.lobo.band.BAND_SAMPLE_RATE
import app.lobo.band.BandStemSeparator
import app.lobo.band.RandomAccessWavReader
import app.lobo.band.StemType
import app.lobo.band.StreamingWavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Manages the optional **HTDemucs 4-Stem AI ONNX model** (`htdemucs_fp16weights.onnx`, ~166 MB)
 * so users who want neural studio-grade stem separation can download it on demand (or import a
 * local `.onnx` file) without bloating the Lobo APK.
 */
object BandAiModelManager {
    const val DEFAULT_MODEL_URL =
        "https://huggingface.co/StemSplitio/htdemucs-onnx/resolve/main/htdemucs_fp16weights.onnx"
    private const val PREFS = "lobo_band_prefs"
    private const val KEY_URL = "onnx_model_url"

    data class ModelState(
        val installed: Boolean = false,
        val sizeBytes: Long = 0L,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val modelUrl: String = DEFAULT_MODEL_URL,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(ModelState())
    val state: StateFlow<ModelState> = _state.asStateFlow()

    @Volatile private var cancelDownload = false

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun modelFile(context: Context): File = File(File(context.filesDir, "band/models"), "htdemucs.onnx")

    fun refresh(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = prefs.getString(KEY_URL, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL_URL
        val f = modelFile(context)
        val ok = f.isFile && f.length() > 10_000_000L
        _state.value = _state.value.copy(
            installed = ok,
            sizeBytes = if (ok) f.length() else 0L,
            modelUrl = url,
        )
    }

    fun setModelUrl(context: Context, url: String) {
        val cleaned = url.trim().ifBlank { DEFAULT_MODEL_URL }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_URL, cleaned).apply()
        _state.value = _state.value.copy(modelUrl = cleaned, error = null)
    }

    fun cancelDownload() {
        cancelDownload = true
    }

    suspend fun downloadModel(context: Context, customUrl: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (_state.value.downloading) return@withContext false
        cancelDownload = false
        val url = (customUrl ?: _state.value.modelUrl).trim().ifBlank { DEFAULT_MODEL_URL }
        setModelUrl(context, url)

        val target = modelFile(context)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "htdemucs.onnx.part")
        _state.value = _state.value.copy(
            downloading = true,
            progress = 0f,
            downloadedBytes = 0L,
            totalBytes = 0L,
            error = null,
        )

        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Lobo-Band/1.0 (+https://github.com/Goriorz/Lobo)")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val body = resp.body
                val total = body.contentLength()
                var readTotal = 0L
                body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(65_536)
                        var lastEmit = 0L
                        while (true) {
                            if (cancelDownload) throw InterruptedException("Download cancelled")
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            readTotal += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                val p = if (total > 0L) (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                _state.value = _state.value.copy(
                                    progress = p,
                                    downloadedBytes = readTotal,
                                    totalBytes = total,
                                )
                            }
                        }
                    }
                }
            }
            if (part.length() < 10_000_000L) {
                throw IOException("Downloaded file is too small to be an HTDemucs ONNX model")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw IOException("Failed to save ONNX model file")
            _state.value = _state.value.copy(
                installed = true,
                sizeBytes = target.length(),
                downloading = false,
                progress = 1f,
                error = null,
            )
            true
        } catch (t: Throwable) {
            runCatching { part.delete() }
            val msg = if (t is InterruptedException) null else (t.message ?: t.javaClass.simpleName)
            _state.value = _state.value.copy(
                downloading = false,
                progress = 0f,
                error = msg,
            )
            false
        }
    }

    suspend fun importLocalModel(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val target = modelFile(context)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "htdemucs.onnx.part")
        _state.value = _state.value.copy(downloading = true, progress = 0f, error = null)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(65_536)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            } ?: throw IOException("Cannot open selected ONNX file")
            if (part.length() < 1_000_000L) throw IOException("Selected file is not a valid ONNX model")
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw IOException("Failed to import ONNX model")
            _state.value = _state.value.copy(
                installed = true,
                sizeBytes = target.length(),
                downloading = false,
                progress = 1f,
                error = null,
            )
            true
        } catch (t: Throwable) {
            runCatching { part.delete() }
            _state.value = _state.value.copy(
                downloading = false,
                progress = 0f,
                error = t.message ?: t.javaClass.simpleName,
            )
            false
        }
    }

    fun deleteModel(context: Context) {
        runCatching { modelFile(context).delete() }
        _state.value = _state.value.copy(installed = false, sizeBytes = 0L, error = null)
    }
}

/**
 * Runs **HTDemucs 4-Stem ONNX** (`[1, 2, 343980]` -> `[1, 4, 2, 343980]` in `[drums, bass, other, vocals]`
 * order) directly on Android via ONNX Runtime (`com.microsoft.onnxruntime:onnxruntime-android`),
 * using overlapping 7.8s segments with triangular crossfade overlap-add so memory stays bounded.
 */
object BandOnnxStemSeparator {
    private const val SEGMENT_SAMPLES = 343_980 // 7.8 s @ 44.1 kHz (HTDemucs standard)
    private const val OVERLAP_RATIO = 0.20

    fun separateWithOnnx(
        modelFile: File,
        inputWav: File,
        outputDir: File,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): BandStemSeparator.StemFiles {
        require(modelFile.isFile) { "HTDemucs ONNX model is not installed" }
        outputDir.mkdirs()

        val files = BandStemSeparator.StemFiles(
            drums = File(outputDir, "${StemType.DRUMS.fileBase}.wav"),
            vocals = File(outputDir, "${StemType.VOCALS.fileBase}.wav"),
            bass = File(outputDir, "${StemType.BASS.fileBase}.wav"),
            other = File(outputDir, "${StemType.OTHER.fileBase}.wav"),
        )

        val env = OrtEnvironment.getEnvironment()
        val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }

        opts.use { sessionOpts ->
            env.createSession(modelFile.absolutePath, sessionOpts).use { session ->
                val inputName = session.inputNames.firstOrNull() ?: "mix"
                val outputName = session.outputNames.firstOrNull() ?: "stems"

                RandomAccessWavReader(inputWav).use { reader ->
                    val sr = reader.info.sampleRate
                    require(sr == BAND_SAMPLE_RATE) { "HTDemucs ONNX expects 44100 Hz WAV, got $sr Hz" }
                    val totalFrames = reader.info.totalFrames
                    require(totalFrames > 0L) { "Empty WAV input" }

                    val segLen = SEGMENT_SAMPLES
                    val overlap = (segLen * OVERLAP_RATIO).toInt()
                    val stride = segLen - overlap

                    val inL = FloatArray(segLen)
                    val inR = FloatArray(segLen)
                    val tensorBuf = FloatArray(2 * segLen)

                    // Overlap buffers for the 4 stems (only overlap samples kept between chunks -> tiny RAM!)
                    // HTDemucs stem order: 0=drums, 1=bass, 2=other, 3=vocals
                    val prevTailL = Array(4) { FloatArray(overlap) }
                    val prevTailR = Array(4) { FloatArray(overlap) }
                    val emitL = Array(4) { FloatArray(segLen) }
                    val emitR = Array(4) { FloatArray(segLen) }

                    val wDrums = StreamingWavWriter(files.drums, sr, 2)
                    val wBass = StreamingWavWriter(files.bass, sr, 2)
                    val wOther = StreamingWavWriter(files.other, sr, 2)
                    val wVocals = StreamingWavWriter(files.vocals, sr, 2)
                    val writers = arrayOf(wDrums, wBass, wOther, wVocals)

                    try {
                        var pos = 0L
                        var chunkIndex = 0
                        var writtenFrames = 0L
                        while (pos < totalFrames) {
                            if (isCancelled()) throw InterruptedException("ONNX separation cancelled")

                            inL.fill(0f)
                            inR.fill(0f)
                            val toRead = min(segLen.toLong(), totalFrames - pos).toInt()
                            reader.readStereoFloats(pos, toRead, inL, inR, 0)

                            // Normalize planar stereo input [1, 2, segLen]
                            System.arraycopy(inL, 0, tensorBuf, 0, segLen)
                            System.arraycopy(inR, 0, tensorBuf, segLen, segLen)

                            OnnxTensor.createTensor(
                                env,
                                FloatBuffer.wrap(tensorBuf),
                                longArrayOf(1L, 2L, segLen.toLong()),
                            ).use { inputTensor ->
                                session.run(mapOf(inputName to inputTensor)).use { result ->
                                    val outTensor = result.get(outputName).orElse(result.get(0)) as OnnxTensor
                                    val fb = outTensor.floatBuffer
                                    // Layout: [1, S, 2, segLen], where S >= 4 (0=drums, 1=bass, 2=other, 3=vocals)
                                    val isLast = (pos + segLen >= totalFrames)
                                    val emitCount = if (isLast) {
                                        (totalFrames - writtenFrames).toInt().coerceIn(0, segLen)
                                    } else {
                                        stride
                                    }

                                    for (s in 0 until 4) {
                                        val baseL = s * 2 * segLen
                                        val baseR = baseL + segLen
                                        // Read stem s Left and Right
                                        fb.position(baseL)
                                        fb.get(emitL[s], 0, segLen)
                                        fb.position(baseR)
                                        fb.get(emitR[s], 0, segLen)

                                        // Crossfade the leading overlap region with previous chunk's tail
                                        if (chunkIndex > 0) {
                                            val fadeLen = min(overlap, emitCount)
                                            for (i in 0 until fadeLen) {
                                                val w = i.toFloat() / overlap.toFloat()
                                                val inv = 1f - w
                                                emitL[s][i] = prevTailL[s][i] * inv + emitL[s][i] * w
                                                emitR[s][i] = prevTailR[s][i] * inv + emitR[s][i] * w
                                            }
                                        }

                                        // Save trailing overlap for next chunk before writing
                                        if (!isLast) {
                                            System.arraycopy(emitL[s], stride, prevTailL[s], 0, overlap)
                                            System.arraycopy(emitR[s], stride, prevTailR[s], 0, overlap)
                                        }

                                        writers[s].writeStereoFloats(emitL[s], emitR[s], 0, emitCount)
                                    }
                                    writtenFrames += emitCount
                                }
                            }

                            chunkIndex++
                            pos += stride
                            onProgress((writtenFrames.toFloat() / max(1L, totalFrames).toFloat()).coerceIn(0f, 1f))
                            if (writtenFrames >= totalFrames) break
                        }
                    } finally {
                        writers.forEach { runCatching { it.close() } }
                    }
                }
            }
        }
        return files
    }
}
