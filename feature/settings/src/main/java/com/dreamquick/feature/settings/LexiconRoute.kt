package com.dreamquick.feature.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dreamquick.core.domain.repository.LexiconRepository

const val lexiconRoute = "settings/lexicon"

fun NavGraphBuilder.lexiconScreen(
    lexiconRepository: LexiconRepository,
    onBack: () -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(route = lexiconRoute) {
        if (!enabled()) return@composable
        LexiconRoute(
            lexiconRepository = lexiconRepository,
            onBack = onBack,
        )
    }
}

@Composable
private fun LexiconRoute(
    lexiconRepository: LexiconRepository,
    onBack: () -> Unit,
) {
    val viewModel: LexiconViewModel = viewModel(
        factory = LexiconViewModel.factory(lexiconRepository),
    )

    LexiconScreen(
        viewModel = viewModel,
        onBack = onBack,
    )
}
