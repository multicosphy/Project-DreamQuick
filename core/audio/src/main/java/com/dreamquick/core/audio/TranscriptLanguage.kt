package com.dreamquick.core.audio

/** Script hints for our zh/en recognizer. Mixed/indeterminate text must not inherit the UI locale. */
internal fun transcriptLanguage(text: String): String {
    val chinese = text.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
    val latin = text.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.LATIN }
    return when {
        chinese && latin -> "mul"
        chinese -> "zh-CN"
        latin -> "en"
        else -> "und"
    }
}
