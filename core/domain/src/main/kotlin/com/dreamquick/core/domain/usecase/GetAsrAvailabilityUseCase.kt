package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.model.asr.AsrAvailabilityStatus

class GetAsrAvailabilityUseCase(
    private val asrAvailabilityProvider: AsrAvailabilityProvider,
) {
    suspend operator fun invoke(): AsrAvailabilityStatus {
        return asrAvailabilityProvider.getAvailabilityStatus()
    }
}
