package com.dreamquick.core.audio

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.dreamquick.core.domain.asr.AsrConfig
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.coroutines.resume

class RealAsrEngine(
    context: Context,
    private val defaultConfig: AsrConfig = AsrConfig(),
) : AsrEngine {
    private val appContext = context.applicationContext

    override suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String?,
    ): AsrResult = withContext(Dispatchers.IO) {
        val localeTag = preferredLanguage ?: defaultConfig.languageCode ?: "zh-CN"

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return@withContext failureResult(
                languageCode = localeTag,
                errorCode = "UNSUPPORTED_ANDROID_VERSION",
            )
        }

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            return@withContext failureResult(
                languageCode = localeTag,
                errorCode = "RECOGNIZER_UNAVAILABLE",
            )
        }

        val audioFile = File(localUri)
        if (!audioFile.exists() || audioFile.length() <= 0L) {
            return@withContext failureResult(
                languageCode = localeTag,
                errorCode = "AUDIO_FILE_UNAVAILABLE",
            )
        }

        val decodedAudio = try {
            decodeToPcmFile(
                sourceFile = audioFile,
                maxDurationMs = defaultConfig.maxDurationMs,
            )
        } catch (throwable: Throwable) {
            return@withContext failureResult(
                languageCode = localeTag,
                errorCode = throwable::class.simpleName ?: "PCM_DECODE_FAILED",
            )
        }

        try {
            transcribePcmFile(
                pcmFile = decodedAudio.pcmFile,
                sampleRate = decodedAudio.sampleRate,
                channelCount = decodedAudio.channelCount,
                languageCode = localeTag,
            )
        } finally {
            decodedAudio.pcmFile.delete()
        }
    }

    private suspend fun transcribePcmFile(
        pcmFile: File,
        sampleRate: Int,
        channelCount: Int,
        languageCode: String,
    ): AsrResult = withContext(Dispatchers.Main.immediate) {
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        val pfd = ParcelFileDescriptor.open(pcmFile, ParcelFileDescriptor.MODE_READ_ONLY)

        try {
            suspendCancellableCoroutine { continuation ->
                var partialText = ""

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) = Unit

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() = Unit

                    override fun onError(error: Int) {
                        if (!continuation.isActive) return
                        val status = if (partialText.isNotBlank()) TranscriptStatus.PARTIAL else TranscriptStatus.FAILED
                        continuation.resume(
                            buildResult(
                                rawText = partialText,
                                languageCode = languageCode,
                                confidenceAvg = null,
                                status = status,
                                errorCode = speechErrorCode(error),
                            ),
                        )
                    }

                    override fun onResults(results: Bundle?) {
                        if (!continuation.isActive) return
                        val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val bestText = texts.firstOrNull().orEmpty()
                        val confidenceAvg = confidences
                            ?.takeIf { it.isNotEmpty() }
                            ?.average()
                            ?.toFloat()
                        continuation.resume(
                            buildResult(
                                rawText = bestText,
                                languageCode = languageCode,
                                confidenceAvg = confidenceAvg,
                                status = if (bestText.isBlank()) TranscriptStatus.FAILED else TranscriptStatus.SUCCESS,
                                errorCode = if (bestText.isBlank()) "EMPTY_TRANSCRIPT" else null,
                            ),
                        )
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        partialText = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                continuation.invokeOnCancellation {
                    runCatching { recognizer.cancel() }
                    runCatching { recognizer.destroy() }
                    runCatching { pfd.close() }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, defaultConfig.preferOffline)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pfd)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, channelCount)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, sampleRate)
                }

                recognizer.startListening(intent)
            }
        } finally {
            runCatching { recognizer.destroy() }
            runCatching { pfd.close() }
        }
    }

    private fun buildResult(
        rawText: String,
        languageCode: String,
        confidenceAvg: Float?,
        status: TranscriptStatus,
        errorCode: String?,
    ): AsrResult {
        val normalizedText = if (defaultConfig.enableNormalization) {
            TranscriptTextNormalizer.normalize(rawText)
        } else {
            rawText.trim()
        }
        return AsrResult(
            text = rawText.trim(),
            normalizedText = normalizedText,
            languageCode = languageCode,
            confidenceAvg = confidenceAvg,
            engineType = "platform",
            engineName = "android-speech-recognizer",
            status = status,
            errorCode = errorCode,
            failureReason = if (status == TranscriptStatus.FAILED) {
                AsrFailureReason.EngineRuntimeFailed
            } else {
                null
            },
            performanceMetrics = TranscriptPerformanceMetrics.create(),
        )
    }

    private fun failureResult(
        languageCode: String,
        errorCode: String?,
    ): AsrResult {
        return AsrResult(
            text = "",
            normalizedText = "",
            languageCode = languageCode,
            confidenceAvg = null,
            engineType = "platform",
            engineName = "android-speech-recognizer",
            status = TranscriptStatus.FAILED,
            errorCode = errorCode,
            failureReason = AsrFailureReason.EngineRuntimeFailed,
            performanceMetrics = TranscriptPerformanceMetrics.create(),
        )
    }

    private fun speechErrorCode(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
            SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
            SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
            SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
            SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
            else -> "ERROR_UNKNOWN_$error"
        }
    }

    private data class DecodedPcmAudio(
        val pcmFile: File,
        val sampleRate: Int,
        val channelCount: Int,
    )

    private fun decodeToPcmFile(
        sourceFile: File,
        maxDurationMs: Long?,
    ): DecodedPcmAudio {
        val extractor = MediaExtractor()
        val outputFile = File(appContext.cacheDir, "transcript-${UUID.randomUUID()}.pcm")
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

            FileOutputStream(outputFile).use { outputStream ->
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false

                while (!outputDone) {
                    if (!inputDone) {
                        val inputBufferIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inputBufferIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inputBufferIndex) ?: error("Missing codec input buffer.")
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
                                val presentationTimeUs = extractor.sampleTime
                                if (maxDurationMs != null && presentationTimeUs / 1000L > maxDurationMs) {
                                    codec.queueInputBuffer(
                                        inputBufferIndex,
                                        0,
                                        0,
                                        presentationTimeUs,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(
                                        inputBufferIndex,
                                        0,
                                        sampleSize,
                                        presentationTimeUs,
                                        0,
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        outputBufferIndex >= 0 -> {
                            val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                            if (outputBuffer != null && bufferInfo.size > 0) {
                                val chunk = ByteArray(bufferInfo.size)
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                outputBuffer.get(chunk)
                                outputStream.write(chunk)
                            }
                            codec.releaseOutputBuffer(outputBufferIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }

                        outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outputFormat = codec.outputFormat
                            sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channelCount = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                }
            }

            return DecodedPcmAudio(
                pcmFile = outputFile,
                sampleRate = sampleRate,
                channelCount = channelCount,
            )
        } catch (throwable: Throwable) {
            outputFile.delete()
            throw throwable
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
