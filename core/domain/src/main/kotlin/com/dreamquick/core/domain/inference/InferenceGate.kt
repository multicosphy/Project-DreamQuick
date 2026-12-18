package com.dreamquick.core.domain.inference

import kotlinx.coroutines.sync.Mutex

/** Shared by the application-scoped voice and semantic engines, never by capture or reading. */
object InferenceGate {
    val mutex = Mutex()
}
