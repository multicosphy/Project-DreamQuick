package com.dreamquick.core.audio

import android.os.Build
import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.domain.inference.InferenceGate
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SherpaModelManager(
    private val installer: SherpaAssetInstaller,
    private val config: SherpaOnnxEngineConfig,
) : AsrAvailabilityProvider {
    internal val nativeAccess get() = InferenceGate.mutex

    // Only the actual transcription owns an OfflineRecognizer. A readiness probe never opens JNI.
    override suspend fun getAvailabilityStatus(): AsrAvailabilityStatus = withContext(Dispatchers.IO) {
        val supported = setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        if (Build.SUPPORTED_ABIS.none { it in supported }) {
            return@withContext AsrAvailabilityStatus.UnsupportedAbi
        }
        val directory = installer.getInstalledModelDir() ?: return@withContext AsrAvailabilityStatus.ModelMissing
        if (listOf(config.modelFileName, config.tokensFileName).all {
                val file = File(directory, it)
                file.isFile && file.length() > 0
            }
        ) AsrAvailabilityStatus.Ready else AsrAvailabilityStatus.ModelCorrupted
    }

    fun getModelDir(): String? = installer.getInstalledModelDir()?.absolutePath
}
