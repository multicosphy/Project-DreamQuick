package com.dreamquick.core.audio

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.io.File

data class SherpaOnnxEngineConfig(
    val assetModelDir: String = "sherpa-onnx/sherpa-onnx-paraformer-zh-2023-09-14",
    val installedModelVersion: String = "sherpa-onnx-paraformer-zh-2023-09-14",
    val modelType: String = "paraformer",
    val modelFileName: String = "model.int8.onnx",
    val tokensFileName: String = "tokens.txt",
    val numThreads: Int = 2,
    val sampleRate: Int = 16_000,
    val featureDim: Int = 80,
    val maxAudioDurationMs: Long = 10 * 60 * 1000L,
    val maxDecodedSampleBytes: Int = 40 * 1024 * 1024,
    val decodeTimeoutMs: Long = 120_000L,
    val decodeStallTimeoutMs: Long = 15_000L,
    val recognitionTimeoutMs: Long = 30_000L,
    val recognitionTimeoutMultiplier: Double = 2.0,
    val recognitionTimeoutOverheadMs: Long = 30_000L,
    val maxRecognitionTimeoutMs: Long = 20 * 60 * 1000L,
    val languageCode: String? = "zh-CN",
    val enableInt8: Boolean = true,
) {
    init {
        require(sampleRate in 1..192_000 && numThreads > 0 && maxDecodedSampleBytes >= 4)
        require(maxAudioDurationMs in 1..(Long.MAX_VALUE / 192_000))
        require(decodeTimeoutMs > 0 && decodeStallTimeoutMs in 1..decodeTimeoutMs)
        require(recognitionTimeoutMs > 0 && maxRecognitionTimeoutMs >= recognitionTimeoutMs)
        require(recognitionTimeoutMultiplier.isFinite() && recognitionTimeoutMultiplier > 0 && recognitionTimeoutOverheadMs >= 0)
    }

    fun resolveModelPath(modelDir: String): String = File(modelDir, modelFileName).absolutePath

    fun resolveTokensPath(modelDir: String): String = File(modelDir, tokensFileName).absolutePath

    fun recognitionTimeoutFor(audioDurationMs: Long): Long {
        if (audioDurationMs <= 0L) return recognitionTimeoutMs
        return (audioDurationMs * recognitionTimeoutMultiplier + recognitionTimeoutOverheadMs)
            .toLong()
            .coerceAtLeast(recognitionTimeoutMs)
            .coerceAtMost(maxRecognitionTimeoutMs)
    }

    fun buildRecognizerConfig(modelDir: String): OfflineRecognizerConfig {
        return OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                paraformer = OfflineParaformerModelConfig(
                    model = resolveModelPath(modelDir),
                ),
                numThreads = numThreads,
                modelType = modelType,
                tokens = resolveTokensPath(modelDir),
            ),
        )
    }
}
