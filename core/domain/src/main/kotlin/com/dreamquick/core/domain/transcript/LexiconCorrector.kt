package com.dreamquick.core.domain.transcript

import com.dreamquick.core.model.lexicon.CorrectedTextResult
import com.dreamquick.core.model.lexicon.UserLexiconItem

interface LexiconCorrector {
    fun correct(
        rawText: String,
        lexicon: List<UserLexiconItem>,
    ): CorrectedTextResult
}
