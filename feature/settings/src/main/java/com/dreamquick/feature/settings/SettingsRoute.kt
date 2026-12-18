package com.dreamquick.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val settingsRoute = "settings"

fun NavGraphBuilder.settingsScreen(
    onOpenWake: () -> Unit,
    onOpenLexicon: () -> Unit,
    onBack: () -> Unit,
    onOpenStorage: () -> Unit,
    languageTag: () -> String,
    onLanguageChange: (String) -> Unit,
    lockEnabled: () -> Boolean,
    onLockChange: (Boolean) -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(route = settingsRoute) {
        if (!enabled()) return@composable
        SettingsScreen(
            onOpenWake = onOpenWake,
            onOpenLexicon = onOpenLexicon,
            onBack = onBack,
            onOpenStorage = onOpenStorage,
            languageTag = languageTag(),
            onLanguageChange = onLanguageChange,
            lockEnabled = lockEnabled(),
            onLockChange = onLockChange,
        )
    }
}
