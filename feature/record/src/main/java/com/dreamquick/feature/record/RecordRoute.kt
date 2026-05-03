package com.dreamquick.feature.record

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.usecase.StartRecordingUseCase
import com.dreamquick.core.domain.usecase.StopRecordingUseCase

const val recordRoute = "record"

fun NavGraphBuilder.recordScreen(
    startRecordingUseCase: StartRecordingUseCase,
    stopRecordingUseCase: StopRecordingUseCase,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    composable(route = recordRoute) {
        RecordRoute(
            startRecordingUseCase = startRecordingUseCase,
            stopRecordingUseCase = stopRecordingUseCase,
            onBack = onBack,
            onSaved = onSaved,
        )
    }
}

@Composable
private fun RecordRoute(
    startRecordingUseCase: StartRecordingUseCase,
    stopRecordingUseCase: StopRecordingUseCase,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val viewModel: RecordViewModel = viewModel(
        factory = RecordViewModel.factory(
            startRecordingUseCase = startRecordingUseCase,
            stopRecordingUseCase = stopRecordingUseCase,
        ),
    )

    RecordScreen(
        viewModel = viewModel,
        onBack = onBack,
        onSaved = onSaved,
    )
}
