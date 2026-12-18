package com.dreamquick.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val homeRoute = "home"

fun NavGraphBuilder.homeScreen(
    onOpenRecord: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable(route = homeRoute) {
        HomeScreen(onOpenRecord, onOpenHistory, onOpenSettings)
    }
}
