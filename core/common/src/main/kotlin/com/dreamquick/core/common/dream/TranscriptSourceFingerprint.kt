package com.dreamquick.core.common.dream

import com.dreamquick.core.model.transcript.TranscriptData
import java.security.MessageDigest

fun transcriptSourceFingerprint(transcriptData: TranscriptData): String {
    val preferredText = resolvePreferredTranscriptText(
        editedText = transcriptData.transcriptTextEdited,
        normalizedText = transcriptData.transcriptTextNormalized,
        rawText = transcriptData.transcriptText,
    )
    val source = "${transcriptData.version}\n$preferredText"
    val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
    return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
}
