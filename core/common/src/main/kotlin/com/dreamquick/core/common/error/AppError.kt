package com.dreamquick.core.common.error

sealed interface AppError {
    data object Unknown : AppError
}
