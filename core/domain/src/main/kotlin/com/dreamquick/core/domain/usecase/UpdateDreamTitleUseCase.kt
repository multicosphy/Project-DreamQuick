package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.DreamRepository

class UpdateDreamTitleUseCase(
    private val dreamRepository: DreamRepository,
) {
    suspend operator fun invoke(
        dreamEntryId: String,
        title: String,
    ) {
        val finalTitle = title.trim().takeIf { it.isNotEmpty() }
        dreamRepository.updateTitleFinal(
            dreamEntryId = dreamEntryId,
            titleFinal = finalTitle,
        )
    }
}
