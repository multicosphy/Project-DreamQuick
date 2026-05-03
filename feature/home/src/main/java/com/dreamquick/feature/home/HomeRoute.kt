package com.dreamquick.feature.home

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.repository.DreamRepository

const val homeRoute = "home"

fun NavGraphBuilder.homeScreen(
    dreamRepository: DreamRepository,
    onOpenRecord: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    composable(route = homeRoute) {
        HomeRoute(
            dreamRepository = dreamRepository,
            onOpenRecord = onOpenRecord,
            onOpenHistory = onOpenHistory,
            onOpenSettings = onOpenSettings,
            onOpenDetail = onOpenDetail,
        )
    }
}

@Composable
private fun HomeRoute(
    dreamRepository: DreamRepository,
    onOpenRecord: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(dreamRepository),
    )

    HomeScreen(
        viewModel = viewModel,
        onOpenRecord = onOpenRecord,
        onOpenHistory = onOpenHistory,
        onOpenSettings = onOpenSettings,
        onOpenDetail = onOpenDetail,
    )
}
