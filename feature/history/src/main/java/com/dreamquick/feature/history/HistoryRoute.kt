package com.dreamquick.feature.history

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase

const val historyRoute = "history"

fun NavGraphBuilder.historyScreen(
    dreamRepository: DreamRepository,
    updateDreamTitleUseCase: UpdateDreamTitleUseCase,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    semanticResults: (@Composable (String) -> Unit)? = null,
    onWrite: (() -> Unit)? = null,
    onOpenDraft: ((String) -> Unit)? = null,
    enabled: () -> Boolean = { true },
) {
    composable(route = historyRoute) {
        if (!enabled()) return@composable
        HistoryRoute(
            dreamRepository = dreamRepository,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
            onBack = onBack,
            onOpenDetail = onOpenDetail,
            semanticResults = semanticResults,
            onWrite = onWrite,
            onOpenDraft = onOpenDraft,
        )
    }
}

@Composable
private fun HistoryRoute(
    dreamRepository: DreamRepository,
    updateDreamTitleUseCase: UpdateDreamTitleUseCase,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    semanticResults: (@Composable (String) -> Unit)?,
    onWrite: (() -> Unit)?,
    onOpenDraft: ((String) -> Unit)?,
) {
    val viewModel: HistoryEditorViewModel = viewModel(
        factory = HistoryEditorViewModel.factory(
            dreamRepository = dreamRepository,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
        ),
    )

    HistoryEditorScreen(
        viewModel = viewModel,
        onBack = onBack,
        onOpenDetail = onOpenDetail,
        semanticResults = semanticResults,
        onWrite = onWrite,
        onOpenDraft = onOpenDraft,
    )
}
