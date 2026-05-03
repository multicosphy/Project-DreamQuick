package com.dreamquick.feature.settings

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val settingsRoute = "settings"

fun NavGraphBuilder.settingsScreen(
    onOpenLexicon: () -> Unit,
    onBack: () -> Unit,
) {
    composable(route = settingsRoute) {
        SettingsRoute(
            onOpenLexicon = onOpenLexicon,
            onBack = onBack,
        )
    }
}

@Composable
private fun SettingsRoute(
    onOpenLexicon: () -> Unit,
    onBack: () -> Unit,
) {
    SettingsScreen(
        onOpenLexicon = onOpenLexicon,
        onBack = onBack,
    )
}
