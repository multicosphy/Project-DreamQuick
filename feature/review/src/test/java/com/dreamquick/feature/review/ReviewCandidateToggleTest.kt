package com.dreamquick.feature.review

import com.dreamquick.core.model.ai.AiCandidateTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewCandidateToggleTest {
    @Test
    fun `toggles motif candidates for review confirmation`() {
        val state = ReviewUiState(
            motifCandidates = listOf(
                AiCandidateTag(
                    value = "威胁或追逐",
                    type = "motif",
                    confidence = 0f,
                    sourceSpanStart = 0,
                    sourceSpanEnd = 2,
                    confirmed = false,
                ),
            ),
        )

        val confirmed = state.withCandidateToggled(
            type = "motif",
            value = "威胁或追逐",
            confirmed = true,
        )
        val cleared = confirmed.withCandidateToggled(
            type = "motif",
            value = "威胁或追逐",
            confirmed = false,
        )

        assertTrue(confirmed.motifCandidates.single().confirmed)
        assertFalse(cleared.motifCandidates.single().confirmed)
    }
}
