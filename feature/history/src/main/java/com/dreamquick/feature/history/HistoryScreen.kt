package com.dreamquick.feature.history

import androidx.compose.runtime.Composable

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    HistoryEditorScreen(viewModel, onBack, onOpenDetail)
}
