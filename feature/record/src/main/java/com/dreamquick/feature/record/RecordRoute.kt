package com.dreamquick.feature.record

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.recorder.RecordingController

const val recordRoute = "record"

fun NavGraphBuilder.captureScreen(
    recordingController: RecordingController,
    onWrite: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    protectRecovery: (() -> Unit) -> Unit = { it() },
    unlocked: () -> Boolean = { true },
) {
    composable(route = recordRoute) {
        val viewModel: RecordViewModel = viewModel(
            factory = RecordViewModel.factory(recordingController),
        )
        RecordScreen(viewModel, onWrite, onOpenHistory, onOpenSettings, protectRecovery, unlocked)
    }
}
