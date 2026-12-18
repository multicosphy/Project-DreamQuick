package com.dreamquick.feature.wake

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.wake.WakeReminderCoordinator

const val wakeRoute = "wake"

fun NavGraphBuilder.wakeScreen(
    reminders: WakeReminderCoordinator,
    onBack: () -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(route = wakeRoute) {
        if (!enabled()) return@composable
        WakeRoute(
            reminders = reminders,
            onBack = onBack,
        )
    }
}

@Composable
private fun WakeRoute(
    reminders: WakeReminderCoordinator,
    onBack: () -> Unit,
) {
    val viewModel: WakeViewModel = viewModel(
        factory = WakeViewModel.factory(
            reminders = reminders,
        ),
    )
    WakeScreen(
        viewModel = viewModel,
        onBack = onBack,
    )
}
