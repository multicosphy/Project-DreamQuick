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
    val recognitionTimeoutMs: Long = 30_000L,
    val languageCode: String? = "zh-CN",
    val enableInt8: Boolean = true,
) {
    fun resolveModelPath(modelDir: String): String = File(modelDir, modelFileName).absolutePath

    fun resolveTokensPath(modelDir: String): String = File(modelDir, tokensFileName).absolutePath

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
