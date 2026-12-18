package com.dreamquick.core.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptStatus
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class SherpaOnnxAsrEngine(
    private val modelManager: SherpaModelManager,
    private val config: SherpaOnnxEngineConfig,
) : AsrEngine {
    private val operation = Mutex()

    override suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String?,
    ): AsrResult = operation.withLock { withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        context.ensureActive()
        val totalStartAt = SystemClock.elapsedRealtime()
        val language = preferredLanguage ?: "und"
        val audioFile = File(localUri)
        if (!audioFile.isFile) {
            return@withContext failureResult(AsrFailureReason.AudioFileMissing, language, "AUDIO_FILE_MISSING")
        }

        val decodeStartAt = SystemClock.elapsedRealtime()
        val audio = try {
            decodeToMonoSamples(audioFile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: AsrProcessingException) {
            context.ensureActive()
            return@withContext failureResult(failure.reason, language, failure.code)
        } catch (failure: Exception) {
            context.ensureActive()
            return@withContext failureResult(AsrFailureReason.AudioDecodeFailed, language, failure::class.simpleName ?: "AUDIO_DECODE_FAILED")
        }
        val decodeMs = SystemClock.elapsedRealtime() - decodeStartAt
        if (audio.samples.isEmpty()) {
            return@withContext failureResult(AsrFailureReason.AudioDecodeFailed, language, "AUDIO_DECODE_EMPTY")
        }

        modelManager.nativeAccess.withLock {
            context.ensureActive()
            val modelDir = modelManager.getModelDir()
                ?: return@withContext failureResult(AsrFailureReason.ModelNotReady, language, "MODEL_DIR_UNAVAILABLE")
            var recognizer: OfflineRecognizer? = null
            var stream: com.k2fsa.sherpa.onnx.OfflineStream? = null
            try {
                var preparationMs = 0L
                var inferenceMs = 0L
                val result = checkedNativeCall(config.recognitionTimeoutFor(audio.audioDurationMs), SystemClock::elapsedRealtime) { checkpoint ->
                    val preparationStart = SystemClock.elapsedRealtime()
                    val nativeRecognizer = OfflineRecognizer(config = config.buildRecognizerConfig(modelDir))
                    recognizer = nativeRecognizer
                    checkpoint()
                    preparationMs = SystemClock.elapsedRealtime() - preparationStart
                    val nativeStream = nativeRecognizer.createStream()
                    stream = nativeStream
                    checkpoint()
                    nativeStream.acceptWaveform(audio.samples, sampleRate = config.sampleRate)
                    checkpoint()
                    val inferenceStart = SystemClock.elapsedRealtime()
                    nativeRecognizer.decode(nativeStream)
                    checkpoint()
                    val nativeResult = nativeRecognizer.getResult(nativeStream)
                    inferenceMs = SystemClock.elapsedRealtime() - inferenceStart
                    nativeResult
                }
                val rawText = result.text.trim()
                if (rawText.isBlank()) {
                    return@withContext failureResult(AsrFailureReason.RecognitionReturnedEmpty, language, "RECOGNITION_RETURNED_EMPTY")
                }
                AsrResult(
                    text = rawText, normalizedText = rawText, languageCode = transcriptLanguage(rawText),
                    pauses = speechPauses(rawText, result.tokens, result.timestamps, audio.samples, config.sampleRate),
                    confidenceAvg = null, engineType = "local", engineName = "sherpa-onnx-${config.modelType}",
                    status = TranscriptStatus.SUCCESS, errorCode = null, failureReason = null,
                    performanceMetrics = TranscriptPerformanceMetrics.create(
                        modelPreparationMs = preparationMs,
                        audioDecodeMs = (decodeMs - audio.resampleMs).coerceAtLeast(0L),
                        resampleMs = audio.resampleMs, inferenceMs = inferenceMs, normalizationMs = 0L,
                        totalMs = SystemClock.elapsedRealtime() - totalStartAt, audioDurationMs = audio.audioDurationMs,
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AsrProcessingException) {
                context.ensureActive()
                failureResult(failure.reason, language, failure.code)
            } catch (failure: Exception) {
                context.ensureActive()
                failureResult(AsrFailureReason.EngineRuntimeFailed, language, failure::class.simpleName ?: "ENGINE_RUNTIME_FAILED")
            } catch (failure: LinkageError) {
                context.ensureActive()
                failureResult(AsrFailureReason.EngineRuntimeFailed, language, failure::class.simpleName ?: "ENGINE_LINK_FAILED")
            } finally {
                // No detached worker: native calls have returned before either resource is released.
                runCatching { stream?.release() }
                runCatching { recognizer?.release() }
            }
        }
    } }

    private fun failureResult(
        failureReason: AsrFailureReason,
        languageCode: String,
        errorCode: String,
    ): AsrResult {
        return AsrResult(
            text = "",
            normalizedText = "",
            languageCode = languageCode,
            confidenceAvg = null,
            engineType = "local",
            engineName = "sherpa-onnx-${config.modelType}",
            status = TranscriptStatus.FAILED,
            errorCode = errorCode,
            failureReason = failureReason,
            performanceMetrics = null,
        )
    }

    private suspend fun decodeToMonoSamples(sourceFile: File): DecodedAudioSamples {
        val context = currentCoroutineContext()
        val budget = DecodeBudget(config.decodeTimeoutMs, config.decodeStallTimeoutMs, SystemClock::elapsedRealtime)
        fun checkpoint() { context.ensureActive(); budget.check() }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var converter: StreamingPcm16Converter? = null
        var resampleMs = 0L
        try {
            checkpoint()
            extractor.setDataSource(sourceFile.absolutePath)
            checkpoint()
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track found.")
            extractor.selectTrack(track)
            val inputFormat = extractor.getTrackFormat(track)
            checkpoint()
            if (inputFormat.containsKey(MediaFormat.KEY_DURATION) &&
                inputFormat.getLong(MediaFormat.KEY_DURATION) / 1000L > config.maxAudioDurationMs
            ) {
                throw AsrProcessingException(AsrFailureReason.AudioTooLong, "AUDIO_DURATION_LIMIT_EXCEEDED")
            }
            codec = MediaCodec.createDecoderByType(inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing audio mime type."))
            codec.configure(inputFormat, null, null, 0)
            codec.start()
            checkpoint()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                checkpoint()
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex) ?: error("Missing codec input buffer.")
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                            budget.progress()
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                            if (size > 0) budget.progress()
                        }
                    }
                }
                when (val outputIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> checkpoint()
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        try {
                            checkpoint()
                            require(info.size >= 0 && info.offset >= 0) { "Invalid PCM buffer metadata." }
                            if (info.size > 0) {
                                val format = codec.outputFormat
                                val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                                if (encoding != AudioFormat.ENCODING_PCM_16BIT || channels !in 1..2 || rate !in 1..192_000) {
                                    throw AsrProcessingException(AsrFailureReason.UnsupportedAudioFormat, "UNSUPPORTED_PCM_FORMAT")
                                }
                                val sink = converter ?: StreamingPcm16Converter(
                                    channels, rate, config.sampleRate, config.maxAudioDurationMs, config.maxDecodedSampleBytes,
                                    checkpoint = { context.ensureActive(); budget.progress() },
                                ).also { converter = it }
                                if (sink.channelCount != channels || sink.sourceSampleRate != rate) {
                                    throw AsrProcessingException(AsrFailureReason.UnsupportedAudioFormat, "PCM_FORMAT_CHANGED")
                                }
                                val output = codec.getOutputBuffer(outputIndex) ?: error("Missing codec output buffer.")
                                require(info.offset >= 0 && info.size <= output.capacity() - info.offset) { "Invalid PCM buffer bounds." }
                                val view = output.duplicate().apply { clear(); limit(info.offset + info.size); position(info.offset) }
                                val start = SystemClock.elapsedRealtime()
                                sink.accept(view)
                                resampleMs += SystemClock.elapsedRealtime() - start
                            }
                            outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (info.size > 0 || outputDone) budget.progress()
                        } finally {
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }
            }
            checkpoint()
            val start = SystemClock.elapsedRealtime()
            val samples = converter?.finish() ?: FloatArray(0)
            resampleMs += SystemClock.elapsedRealtime() - start
            return DecodedAudioSamples(samples, samples.size * 1000L / config.sampleRate, resampleMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private data class DecodedAudioSamples(val samples: FloatArray, val audioDurationMs: Long, val resampleMs: Long)
    private companion object { const val TIMEOUT_US = 10_000L }
}
