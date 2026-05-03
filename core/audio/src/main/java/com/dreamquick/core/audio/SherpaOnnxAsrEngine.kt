package com.dreamquick.core.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptStatus
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class SherpaOnnxAsrEngine(
    private val modelManager: SherpaModelManager,
    private val config: SherpaOnnxEngineConfig,
) : AsrEngine {
    override suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String?,
    ): AsrResult = withContext(Dispatchers.IO) {
        val totalStartAt = SystemClock.elapsedRealtime()
        val availability = modelManager.checkAvailability()
        if (availability != AsrAvailabilityStatus.Ready) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.ModelNotReady,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = availability.name,
            )
        }

        val audioFile = File(localUri)
        if (!audioFile.exists() || !audioFile.isFile) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.AudioFileMissing,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = "AUDIO_FILE_MISSING",
            )
        }

        val inputDurationMs = runCatching { readAudioDurationMs(audioFile) }.getOrNull()
        if (inputDurationMs != null && inputDurationMs > config.maxAudioDurationMs) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.AudioDecodeFailed,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = "AUDIO_DURATION_LIMIT_EXCEEDED",
            )
        }

        val decodeStartAt = SystemClock.elapsedRealtime()
        val decodedAudio = runCatching {
            decodeToMonoSamples(audioFile)
        }.getOrElse {
            return@withContext failureResult(
                failureReason = AsrFailureReason.AudioDecodeFailed,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = it::class.simpleName ?: "AUDIO_DECODE_FAILED",
            )
        }
        val decodeElapsedMs = SystemClock.elapsedRealtime() - decodeStartAt

        if (decodedAudio.samples.isEmpty()) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.AudioDecodeFailed,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = "AUDIO_DECODE_EMPTY",
            )
        }

        val modelDir = modelManager.getModelDir()
            ?: return@withContext failureResult(
                failureReason = AsrFailureReason.ModelNotReady,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = "MODEL_DIR_UNAVAILABLE",
            )

        var recognizer: OfflineRecognizer? = null
        var stream: com.k2fsa.sherpa.onnx.OfflineStream? = null
        try {
            val modelPreparationStartAt = SystemClock.elapsedRealtime()
            recognizer = OfflineRecognizer(config = config.buildRecognizerConfig(modelDir))
            val modelPreparationMs = SystemClock.elapsedRealtime() - modelPreparationStartAt
            stream = recognizer.createStream()
            stream.acceptWaveform(decodedAudio.samples, sampleRate = decodedAudio.sampleRate)
            val inferenceStartAt = SystemClock.elapsedRealtime()
            val result = withTimeout(config.recognitionTimeoutMs) {
                recognizer.decode(stream)
                recognizer.getResult(stream)
            }
            val inferenceMs = SystemClock.elapsedRealtime() - inferenceStartAt
            val rawText = result.text.trim()
            if (rawText.isBlank()) {
                return@withContext failureResult(
                    failureReason = AsrFailureReason.RecognitionReturnedEmpty,
                    languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                    errorCode = "RECOGNITION_RETURNED_EMPTY",
                )
            }

            return@withContext AsrResult(
                text = rawText,
                normalizedText = rawText,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                confidenceAvg = null,
                engineType = "local",
                engineName = "sherpa-onnx-${config.modelType}",
                status = TranscriptStatus.SUCCESS,
                errorCode = null,
                failureReason = null,
                performanceMetrics = TranscriptPerformanceMetrics.create(
                    modelPreparationMs = modelPreparationMs,
                    audioDecodeMs = (decodeElapsedMs - decodedAudio.resampleMs).coerceAtLeast(0L),
                    resampleMs = decodedAudio.resampleMs,
                    inferenceMs = inferenceMs,
                    normalizationMs = 0L,
                    totalMs = SystemClock.elapsedRealtime() - totalStartAt,
                    audioDurationMs = decodedAudio.audioDurationMs,
                ),
            )
        } catch (_: TimeoutCancellationException) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.RecognitionTimedOut,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = "RECOGNITION_TIMED_OUT",
            )
        } catch (throwable: Throwable) {
            return@withContext failureResult(
                failureReason = AsrFailureReason.EngineRuntimeFailed,
                languageCode = preferredLanguage ?: config.languageCode ?: "zh-CN",
                errorCode = throwable::class.simpleName ?: "ENGINE_RUNTIME_FAILED",
            )
        } finally {
            runCatching { stream?.release() }
            runCatching { recognizer?.release() }
        }
    }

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

    private fun readAudioDurationMs(sourceFile: File): Long {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return 0L
            val format = extractor.getTrackFormat(trackIndex)
            return if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else {
                0L
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun decodeToMonoSamples(sourceFile: File): DecodedAudioSamples {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track found.")

            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mimeType = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing audio mime type.")
            codec = MediaCodec.createDecoderByType(mimeType)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val pcmBytes = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inputBufferIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputBufferIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                            ?: error("Missing codec input buffer.")
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputBufferIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputBufferIndex,
                                0,
                                sampleSize,
                                extractor.sampleTime,
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }

                when (val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channelCount = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }

                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    else -> if (outputBufferIndex >= 0) {
                        val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            outputBuffer.get(chunk)
                            pcmBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outputBufferIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val monoSamples = convertPcm16ToMonoFloatSamples(
                pcmBytes = pcmBytes.toByteArray(),
                channelCount = channelCount,
            )
            val resampleStartAt = SystemClock.elapsedRealtime()
            val normalizedSampleRate = if (sampleRate == config.sampleRate) {
                sampleRate
            } else {
                config.sampleRate
            }
            val resampled = if (sampleRate == config.sampleRate) {
                monoSamples
            } else {
                resampleMonoSamples(
                    input = monoSamples,
                    sourceSampleRate = sampleRate,
                    targetSampleRate = config.sampleRate,
                )
            }
            val resampleMs = SystemClock.elapsedRealtime() - resampleStartAt
            return DecodedAudioSamples(
                samples = resampled,
                sampleRate = normalizedSampleRate,
                audioDurationMs = if (normalizedSampleRate > 0) {
                    (resampled.size * 1000L) / normalizedSampleRate.toLong()
                } else {
                    0L
                },
                resampleMs = resampleMs,
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun convertPcm16ToMonoFloatSamples(
        pcmBytes: ByteArray,
        channelCount: Int,
    ): FloatArray {
        if (pcmBytes.isEmpty()) return FloatArray(0)
        val shortBuffer = ByteBuffer.wrap(pcmBytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val shorts = ShortArray(shortBuffer.remaining())
        shortBuffer.get(shorts)

        if (channelCount <= 1) {
            return FloatArray(shorts.size) { index ->
                shorts[index] / PCM_16_BIT_MAX
            }
        }

        val frameCount = shorts.size / channelCount
        return FloatArray(frameCount) { frameIndex ->
            var sum = 0f
            repeat(channelCount) { channelIndex ->
                val sampleIndex = frameIndex * channelCount + channelIndex
                sum += shorts[sampleIndex] / PCM_16_BIT_MAX
            }
            sum / channelCount
        }
    }

    private fun resampleMonoSamples(
        input: FloatArray,
        sourceSampleRate: Int,
        targetSampleRate: Int,
    ): FloatArray {
        if (input.isEmpty() || sourceSampleRate == targetSampleRate) return input

        val ratio = targetSampleRate.toDouble() / sourceSampleRate.toDouble()
        val targetLength = (input.size * ratio).roundToInt().coerceAtLeast(1)
        return FloatArray(targetLength) { index ->
            val sourcePosition = index / ratio
            val leftIndex = sourcePosition.toInt().coerceIn(0, input.lastIndex)
            val rightIndex = (leftIndex + 1).coerceAtMost(input.lastIndex)
            val fraction = (sourcePosition - leftIndex).toFloat()
            val leftValue = input[leftIndex]
            val rightValue = input[rightIndex]
            leftValue + (rightValue - leftValue) * fraction
        }
    }

    private data class DecodedAudioSamples(
        val samples: FloatArray,
        val sampleRate: Int,
        val audioDurationMs: Long,
        val resampleMs: Long,
    )

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val PCM_16_BIT_MAX = 32768f
    }
}
