package com.dreamquick.core.audio

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SherpaOnnxEngineConfigTest {
    @Test
    fun `official runtime retains the existing paraformer configuration`() {
        val config = SherpaOnnxEngineConfig()
        val modelDir = File("test-model").absolutePath
        val recognizer = config.buildRecognizerConfig(modelDir)

        assertEquals(16_000, recognizer.featConfig.sampleRate)
        assertEquals(80, recognizer.featConfig.featureDim)
        assertEquals("paraformer", recognizer.modelConfig.modelType)
        assertEquals("cpu", recognizer.modelConfig.provider)
        assertEquals(2, recognizer.modelConfig.numThreads)
        assertEquals(File(modelDir, "model.int8.onnx").path, recognizer.modelConfig.paraformer.model)
        assertEquals(File(modelDir, "tokens.txt").path, recognizer.modelConfig.tokens)
        assertEquals("sherpa-onnx-paraformer-zh-2023-09-14", config.installedModelVersion)
    }
}
