package com.dreamquick.core.audio

import android.content.Context
import java.io.File

/** A private legacy install or an already verified on-demand pack. Never unpack assets on reads. */
class SherpaAssetInstaller(
    context: Context,
    config: SherpaOnnxEngineConfig,
    private val resolveDirectory: (() -> File?)? = null,
) {
    private val legacyDir = File(File(context.applicationContext.filesDir, "sherpa-onnx"), config.installedModelVersion)

    fun getInstalledModelDir(): File? {
        val resolver = resolveDirectory
        return if (resolver != null) resolver() else legacyDir.takeIf { it.isDirectory }
    }
}
