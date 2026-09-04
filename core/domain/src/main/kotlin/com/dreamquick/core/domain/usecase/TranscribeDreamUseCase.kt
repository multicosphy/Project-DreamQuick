package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptionWorkflowRepository
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.model.lexicon.CorrectedTextResult
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import java.util.UUID
import kotlin.system.measureTimeMillis

class TranscribeDreamUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRepository: AudioRepository,
    private val transcriptionWorkflowRepository: TranscriptionWorkflowRepository,
    private val asrAvailabilityProvider: AsrAvailabilityProvider,
    private val asrEngine: AsrEngine,
    private val textPostProcessor: TextPostProcessor,
    private val applyLexiconCorrectionUseCase: ApplyLexiconCorrectionUseCase,
) {
    suspend operator fun invoke(dreamEntryId: String) {
        val dreamEntry = dreamRepository.getById(dreamEntryId)
            ?: error("Dream entry not found.")

        val audioAsset = audioRepository.getMainAudio(dreamEntryId)
        if (audioAsset == null) {
            return
        }

        if (!audioRepository.verifyAudioExists(dreamEntryId)) {
            return
        }

        if (asrAvailabilityProvider.getAvailabilityStatus() != AsrAvailabilityStatus.Ready) {
            return
        }

        val job = transcriptionWorkflowRepository.startTranscription(dreamEntry.id)

        try {
            val rawResult = asrEngine.transcribe(
                localUri = audioAsset.localUri,
                fileFormat = audioAsset.fileFormat,
            )
            if (rawResult.status == TranscriptStatus.FAILED) {
                markFailed(
                    dreamEntryId = dreamEntry.id,
                    jobId = job.id,
                    failureReason = rawResult.failureReason,
                    fallbackErrorCode = rawResult.errorCode,
                )
                return
            }

            var correctedResult = CorrectedTextResult(correctedText = rawResult.text)
            val normalizationMs = measureTimeMillis {
                correctedResult = runCatching {
                    val postProcessedText = textPostProcessor.process(rawResult.text)
                    applyLexiconCorrectionUseCase(postProcessedText)
                }.getOrElse {
                    CorrectedTextResult(correctedText = rawResult.text)
                }
            }
            val result = rawResult.copy(
                normalizedText = correctedResult.correctedText,
                performanceMetrics = rawResult.performanceMetrics?.withPostProcessing(
                    normalizationMs = normalizationMs,
                    totalMs = (rawResult.performanceMetrics.totalMs + normalizationMs).coerceAtLeast(normalizationMs),
                ) ?: TranscriptPerformanceMetrics.create(
                    normalizationMs = normalizationMs,
                    totalMs = normalizationMs,
                ),
            )
            println("TranscriptPerformanceMetrics: ${result.performanceMetrics}")

            val transcript = TranscriptData(
                id = UUID.randomUUID().toString(),
                dreamEntryId = dreamEntry.id,
                version = 0,
                transcriptText = result.text,
                transcriptTextNormalized = result.normalizedText,
                transcriptTextEdited = null,
                languageCode = result.languageCode,
                engineType = result.engineType,
                engineName = result.engineName,
                confidenceAvg = result.confidenceAvg,
                status = result.status,
                errorCode = result.errorCode,
                createdAt = System.currentTimeMillis(),
            )
            transcriptionWorkflowRepository.markTranscriptionSucceeded(
                jobId = job.id,
                transcriptData = transcript,
            )
        } catch (throwable: Throwable) {
            markFailed(
                dreamEntryId = dreamEntry.id,
                jobId = job.id,
                failureReason = AsrFailureReason.Unknown,
                fallbackErrorCode = throwable::class.simpleName,
                fallbackMessage = throwable.message,
            )
        }
    }

    private suspend fun markFailed(
        dreamEntryId: String,
        jobId: String,
        failureReason: AsrFailureReason?,
        fallbackErrorCode: String?,
        fallbackMessage: String? = null,
    ) {
        val errorCode = failureReason?.name ?: fallbackErrorCode
        val errorMessage = fallbackMessage ?: failureMessage(failureReason)
        transcriptionWorkflowRepository.markTranscriptionFailed(
            dreamEntryId = dreamEntryId,
            jobId = jobId,
            errorCode = errorCode,
            errorMessage = errorMessage,
        )
    }

    private fun failureMessage(reason: AsrFailureReason?): String {
        return when (reason) {
            AsrFailureReason.NoAudioAsset -> "当前记录没有可用音频，无法开始转写。"
            AsrFailureReason.AudioFileMissing -> "音频文件不存在或不可访问。"
            AsrFailureReason.AudioDecodeFailed -> "音频解码失败，请稍后重试。"
            AsrFailureReason.ModelNotReady -> "Sherpa 模型未就绪，请先检查模型安装状态。"
            AsrFailureReason.EngineRuntimeFailed -> "本地转写引擎运行失败，请稍后重试。"
            AsrFailureReason.RecognitionReturnedEmpty -> "转写结果为空，请重试或更换更清晰的录音。"
            AsrFailureReason.RecognitionTimedOut -> "本地转写超时，请稍后重试。"
            AsrFailureReason.NormalizationFailed -> "转写文本整理失败，请稍后重试。"
            AsrFailureReason.Unknown, null -> "转写失败，请稍后重试。"
        }
    }
}
