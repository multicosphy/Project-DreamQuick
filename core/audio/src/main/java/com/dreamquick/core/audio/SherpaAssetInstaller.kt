package com.dreamquick.core.audio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SherpaAssetInstaller(
    context: Context,
    private val config: SherpaOnnxEngineConfig,
) {
    private val appContext = context.applicationContext
    private val assetManager = appContext.assets
    private val installRootDir = File(appContext.filesDir, "sherpa-onnx")
    private val installDir = File(installRootDir, config.installedModelVersion)
    private val tempInstallDir = File(installRootDir, "${config.installedModelVersion}.installing")

    suspend fun installIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        if (isInstallComplete()) return@withContext true
        cleanIncompleteInstall()
        if (!hasBundledAssets()) return@withContext false

        tempInstallDir.mkdirs()
        copyAssetsToPrivateDir()
        tempInstallDir.renameTo(installDir)
        return@withContext isInstallComplete()
    }

    fun copyAssetsToPrivateDir() {
        copyAssetRecursively(
            assetPath = config.assetModelDir,
            target = tempInstallDir,
        )
    }

    fun cleanIncompleteInstall() {
        if (tempInstallDir.exists()) {
            tempInstallDir.deleteRecursively()
        }
    }

    fun getInstalledModelDir(): File = installDir

    fun hasBundledAssets(): Boolean {
        return runCatching {
            assetManager.list(config.assetModelDir)?.isNotEmpty() == true
        }.getOrDefault(false)
    }

    fun estimateBundledAssetBytes(): Long? {
        return runCatching {
            estimateAssetBytes(config.assetModelDir)
        }.getOrNull()
    }

    private fun isInstallComplete(): Boolean {
        return installDir.exists() &&
            File(installDir, config.modelFileName).isFile &&
            File(installDir, config.tokensFileName).isFile
    }

    private fun copyAssetRecursively(
        assetPath: String,
        target: File,
    ) {
        val children = assetManager.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            assetManager.open(assetPath).use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        }

        target.mkdirs()
        children.forEach { child ->
            val childAssetPath = "$assetPath/$child"
            val childTarget = File(target, child)
            copyAssetRecursively(
                assetPath = childAssetPath,
                target = childTarget,
            )
        }
    }

    private fun estimateAssetBytes(assetPath: String): Long {
        val children = assetManager.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            return assetManager.open(assetPath).use { input ->
                input.available().toLong()
            }
        }

        return children.sumOf { child ->
            estimateAssetBytes("$assetPath/$child")
        }
    }
}
