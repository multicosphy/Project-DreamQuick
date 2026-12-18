package com.dreamquick.app.models

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Android includes cache in dataBytes. User files are a breakdown, never an extra charge. */
internal data class StorageFootprint private constructor(
    val program: Long,
    val dataExcludingCache: Long,
    val cache: Long,
) {
    val total: Long get() = program + dataExcludingCache + cache

    companion object {
        fun fromAndroid(appBytes: Long, dataBytes: Long, cacheBytes: Long): StorageFootprint? {
            if (appBytes <= 0 || cacheBytes !in 0L..dataBytes || appBytes > Long.MAX_VALUE - dataBytes) return null
            return StorageFootprint(appBytes, dataBytes - cacheBytes, cacheBytes)
        }
    }
}

internal data class DiskStats(
    val audio: Long,
    val database: Long,
    val footprint: StorageFootprint?,
    val playDelivery: Boolean,
) {
    /** Without system stats only the named, measurable files may be shown as a subtotal. */
    fun displayedBytes(modelBytes: Long?): Long? =
        footprint?.total ?: modelBytes?.let { audio + database + it }

    companion object {
        suspend fun read(context: Context): DiskStats = withContext(Dispatchers.IO) {
            val recordings = File(context.filesDir, "recordings")
            val audio = if (!recordings.exists()) 0L else checkNotNull(recordings.listFiles())
                .filter { it.isFile }.sumOf { it.length() }
            val db = context.getDatabasePath("dream_quick.db")
            val database = listOf("", "-wal", "-shm").sumOf { File(db.path + it).length() }
            DiskStats(audio, database, context.ownStorage(), canUsePlay(context.packageName, context.installer()))
        }
    }
}

/** Ask only about the current package and user. No usage-access permission is needed. */
private fun Context.ownStorage(): StorageFootprint? {
    return try {
        val manager = getSystemService(StorageStatsManager::class.java) ?: return null
        val volume = getSystemService(StorageManager::class.java)?.getUuidForPath(filesDir) ?: return null
        val stats = manager.queryStatsForPackage(volume, packageName, Process.myUserHandle())
        StorageFootprint.fromAndroid(stats.appBytes, stats.dataBytes, stats.cacheBytes)
    } catch (_: IOException) {
        null
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    }
}

internal fun canUsePlay(packageName: String, installer: String?): Boolean =
    !packageName.endsWith(".preview") && installer == "com.android.vending"

@Suppress("DEPRECATION")
private fun Context.installer(): String? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        packageManager.getInstallSourceInfo(packageName).installingPackageName
    } else {
        packageManager.getInstallerPackageName(packageName)
    }
} catch (_: PackageManager.NameNotFoundException) {
    null
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
