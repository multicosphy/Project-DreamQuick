package com.dreamquick.core.domain.asr

import com.dreamquick.core.model.asr.AsrAvailabilityStatus

interface AsrAvailabilityProvider {
    suspend fun getAvailabilityStatus(): AsrAvailabilityStatus
}
