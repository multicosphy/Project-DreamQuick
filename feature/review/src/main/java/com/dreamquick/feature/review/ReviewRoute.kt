package com.dreamquick.feature.review

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.usecase.ConfirmReviewUseCase
import com.dreamquick.core.domain.usecase.GenerateAiCandidatesUseCase

const val reviewRoute = "review"
private const val dreamEntryIdArg = "dreamEntryId"

fun createReviewRoute(dreamEntryId: String): String = "$reviewRoute?$dreamEntryIdArg=$dreamEntryId"

fun NavGraphBuilder.reviewScreen(
    dreamRepository: DreamRepository,
    transcriptRepository: TranscriptRepository,
    aiResultRepository: AiResultRepository,
    generateAiCandidatesUseCase: GenerateAiCandidatesUseCase,
    confirmReviewUseCase: ConfirmReviewUseCase,
    onBack: () -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(
        route = "$reviewRoute?$dreamEntryIdArg={$dreamEntryIdArg}",
        arguments = listOf(
            navArgument(dreamEntryIdArg) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { backStackEntry ->
        if (!enabled()) return@composable
        ReviewRoute(
            dreamEntryId = backStackEntry.arguments?.getString(dreamEntryIdArg),
            dreamRepository = dreamRepository,
            transcriptRepository = transcriptRepository,
            aiResultRepository = aiResultRepository,
            generateAiCandidatesUseCase = generateAiCandidatesUseCase,
            confirmReviewUseCase = confirmReviewUseCase,
            onBack = onBack,
        )
    }
}

@Composable
private fun ReviewRoute(
    dreamEntryId: String?,
    dreamRepository: DreamRepository,
    transcriptRepository: TranscriptRepository,
    aiResultRepository: AiResultRepository,
    generateAiCandidatesUseCase: GenerateAiCandidatesUseCase,
    confirmReviewUseCase: ConfirmReviewUseCase,
    onBack: () -> Unit,
) {
    val viewModel: ReviewViewModel = viewModel(
        factory = ReviewViewModel.factory(
            dreamEntryId = dreamEntryId,
            dreamRepository = dreamRepository,
            transcriptRepository = transcriptRepository,
            aiResultRepository = aiResultRepository,
            generateAiCandidatesUseCase = generateAiCandidatesUseCase,
            confirmReviewUseCase = confirmReviewUseCase,
        ),
    )

    ReviewResolvedScreen(
        viewModel = viewModel,
        onBack = onBack,
    )
}
