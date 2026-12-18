package com.dreamquick.core.audio

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import java.nio.ByteBuffer

/** Reject unsealed M4A files; this does not repair audio or prove every AAC frame decodes. */
internal fun readFinalizedRecordingDuration(file: File): Long? {
    val metadata = MediaMetadataRetriever()
    return try {
        metadata.setDataSource(file.absolutePath)
        val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            if (extractor.readSampleData(ByteBuffer.allocate(256 * 1024), 0) <= 0) null else duration
        } finally {
            extractor.release()
        }
    } catch (_: RuntimeException) {
        null
    } finally {
        metadata.release()
    }
}
