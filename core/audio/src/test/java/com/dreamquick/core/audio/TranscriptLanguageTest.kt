package com.dreamquick.core.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptLanguageTest {
    @Test fun bilingualAndUnknownAreNotForcedToChinese() {
        assertEquals("zh-CN", transcriptLanguage("那趟车，在17站台。"))
        assertEquals("en", transcriptLanguage("The train left at six."))
        assertEquals("mul", transcriptLanguage("我去 Central Station"))
        assertEquals("und", transcriptLanguage("… 17:13"))
    }
}
