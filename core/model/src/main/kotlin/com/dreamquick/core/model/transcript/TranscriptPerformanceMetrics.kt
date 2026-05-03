package com.dreamquick.core.model.transcript

data class TranscriptPerformanceMetrics(
    val modelPreparationMs: Long = 0L,
    val audioDecodeMs: Long = 0L,
    val resampleMs: Long = 0L,
    val inferenceMs: Long = 0L,
    val normalizationMs: Long = 0L,
    val totalMs: Long = 0L,
    val audioDurationMs: Long = 0L,
    val realTimeFactor: Double? = null,
) {
    fun withPostProcessing(
        normalizationMs: Long,
        totalMs: Long,
    ): TranscriptPerformanceMetrics {
        return copy(
            normalizationMs = normalizationMs,
            totalMs = totalMs,
            realTimeFactor = calculateRealTimeFactor(
                totalMs = totalMs,
                audioDurationMs = audioDurationMs,
            ),
        )
    }

    companion object {
        fun create(
            modelPreparationMs: Long = 0L,
            audioDecodeMs: Long = 0L,
            resampleMs: Long = 0L,
            inferenceMs: Long = 0L,
            normalizationMs: Long = 0L,
            totalMs: Long = 0L,
            audioDurationMs: Long = 0L,
        ): TranscriptPerformanceMetrics {
            return TranscriptPerformanceMetrics(
                modelPreparationMs = modelPreparationMs,
                audioDecodeMs = audioDecodeMs,
                resampleMs = resampleMs,
                inferenceMs = inferenceMs,
                normalizationMs = normalizationMs,
                totalMs = totalMs,
                audioDurationMs = audioDurationMs,
                realTimeFactor = calculateRealTimeFactor(
                    totalMs = totalMs,
                    audioDurationMs = audioDurationMs,
                ),
            )
        }

        private fun calculateRealTimeFactor(
            totalMs: Long,
            audioDurationMs: Long,
        ): Double? {
            if (audioDurationMs <= 0L) return null
            return totalMs.toDouble() / audioDurationMs.toDouble()
        }
    }
}
