package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.model.lexicon.CorrectedTextResult
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import java.util.UUID
import kotlin.system.measureTimeMillis

class TranscribeDreamUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRepository: AudioRepository,
    private val transcriptRepository: TranscriptRepository,
    private val processingJobRepository: ProcessingJobRepository,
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

        val job = processingJobRepository.enqueue(
            dreamEntryId = dreamEntry.id,
            jobType = ProcessingJobType.TRANSCRIBE,
        )
        processingJobRepository.markRunning(job.id)
        dreamRepository.updateProcessingState(
            dreamEntryId = dreamEntry.id,
            processingStatus = ProcessingStatus.TRANSCRIBING,
        )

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

            val version = transcriptRepository.getNextVersion(dreamEntry.id)
            val transcript = TranscriptData(
                id = UUID.randomUUID().toString(),
                dreamEntryId = dreamEntry.id,
                version = version,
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
            transcriptRepository.saveTranscript(
                dreamEntryId = dreamEntry.id,
                transcriptData = transcript,
            )
            dreamRepository.setTranscriptVersion(
                dreamEntryId = dreamEntry.id,
                version = version,
            )
            dreamRepository.updateProcessingState(
                dreamEntryId = dreamEntry.id,
                processingStatus = ProcessingStatus.COMPLETED,
            )
            processingJobRepository.markSuccess(job.id)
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
        dreamRepository.updateProcessingState(
            dreamEntryId = dreamEntryId,
            processingStatus = ProcessingStatus.FAILED,
        )
        val errorCode = failureReason?.name ?: fallbackErrorCode
        val errorMessage = fallbackMessage ?: failureMessage(failureReason)
        processingJobRepository.markFailed(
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
