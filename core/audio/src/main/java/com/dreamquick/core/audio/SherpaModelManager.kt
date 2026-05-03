package com.dreamquick.core.audio

import android.os.Build
import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SherpaModelManager(
    private val installer: SherpaAssetInstaller,
    private val config: SherpaOnnxEngineConfig,
) : AsrAvailabilityProvider {
    override suspend fun getAvailabilityStatus(): AsrAvailabilityStatus {
        return checkAvailability()
    }

    suspend fun checkAvailability(): AsrAvailabilityStatus = withContext(Dispatchers.IO) {
        if (!isAbiSupported()) {
            return@withContext AsrAvailabilityStatus.UnsupportedAbi
        }

        if (!ensureInstalled()) {
            val estimatedBytes = installer.estimateBundledAssetBytes()
            val usableSpace = installer.getInstalledModelDir().parentFile?.usableSpace ?: 0L
            if (estimatedBytes != null && usableSpace < estimatedBytes) {
                return@withContext AsrAvailabilityStatus.InsufficientStorage
            }
            return@withContext AsrAvailabilityStatus.ModelMissing
        }

        if (!verifyIntegrity()) {
            return@withContext AsrAvailabilityStatus.ModelCorrupted
        }

        val modelDir = getModelDir() ?: return@withContext AsrAvailabilityStatus.ModelMissing
        return@withContext if (canInitializeEngine(modelDir)) {
            AsrAvailabilityStatus.Ready
        } else {
            AsrAvailabilityStatus.EngineInitFailed
        }
    }

    fun getModelVersion(): String? {
        return getModelDir()?.let { config.installedModelVersion }
    }

    fun getModelDir(): String? {
        val modelDir = installer.getInstalledModelDir()
        return modelDir.absolutePath.takeIf { modelDir.exists() }
    }

    suspend fun ensureInstalled(): Boolean {
        return installer.installIfNeeded()
    }

    fun verifyIntegrity(): Boolean {
        val modelDir = getModelDir() ?: return false
        val modelFile = File(modelDir, config.modelFileName)
        val tokensFile = File(modelDir, config.tokensFileName)
        return modelFile.isFile &&
            modelFile.length() > 0L &&
            tokensFile.isFile &&
            tokensFile.length() > 0L
    }

    private fun canInitializeEngine(modelDir: String): Boolean {
        return runCatching {
            OfflineRecognizer(config = config.buildRecognizerConfig(modelDir)).useAndRelease()
            true
        }.getOrDefault(false)
    }

    private fun isAbiSupported(): Boolean {
        val supportedAbis = setOf(
            "arm64-v8a",
            "armeabi-v7a",
            "x86_64",
            "x86",
        )
        return Build.SUPPORTED_ABIS.any { it in supportedAbis }
    }

    private fun OfflineRecognizer.useAndRelease() {
        release()
    }
}
