package com.dreamquick.core.model.audio

enum class SourceAudioState {
    Available,
    DeletedByUser,
    MissingUnexpectedly,
    ;

    companion object {
        fun fromStorage(value: String): SourceAudioState {
            return entries.firstOrNull { it.name == value } ?: MissingUnexpectedly
        }
    }
}
