package com.dreamquick.feature.review

import androidx.compose.runtime.Composable

@Composable
fun ReviewScreen(viewModel: ReviewViewModel, onBack: () -> Unit) {
    ReviewResolvedScreen(viewModel, onBack)
}
