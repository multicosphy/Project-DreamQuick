package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.domain.transcript.LexiconCorrector
import com.dreamquick.core.model.lexicon.CorrectedTextResult

class ApplyLexiconCorrectionUseCase(
    private val lexiconRepository: LexiconRepository,
    private val lexiconCorrector: LexiconCorrector,
) {
    suspend operator fun invoke(text: String): CorrectedTextResult {
        if (text.isBlank()) {
            return CorrectedTextResult(correctedText = text)
        }

        val lexicon = lexiconRepository.listEnabled()
        if (lexicon.isEmpty()) {
            return CorrectedTextResult(correctedText = text)
        }

        return lexiconCorrector.correct(
            rawText = text,
            lexicon = lexicon,
        )
    }
}
