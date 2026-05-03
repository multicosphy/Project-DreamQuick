package com.dreamquick.feature.detail

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.usecase.GetAsrAvailabilityUseCase
import com.dreamquick.core.domain.usecase.PauseAudioUseCase
import com.dreamquick.core.domain.usecase.PlayAudioUseCase
import com.dreamquick.core.domain.usecase.TranscribeDreamUseCase
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.domain.usecase.UpdateTranscriptUseCase

const val detailRoute = "detail"
private const val dreamEntryIdArg = "dreamEntryId"

fun createDetailRoute(dreamEntryId: String): String = "$detailRoute?$dreamEntryIdArg=$dreamEntryId"

fun NavGraphBuilder.detailScreen(
    dreamRepository: DreamRepository,
    audioRepository: AudioRepository,
    transcriptRepository: TranscriptRepository,
    processingJobRepository: ProcessingJobRepository,
    audioPlaybackController: AudioPlaybackController,
    playAudioUseCase: PlayAudioUseCase,
    pauseAudioUseCase: PauseAudioUseCase,
    getAsrAvailabilityUseCase: GetAsrAvailabilityUseCase,
    transcribeDreamUseCase: TranscribeDreamUseCase,
    updateTranscriptUseCase: UpdateTranscriptUseCase,
    updateDreamTitleUseCase: UpdateDreamTitleUseCase,
    onOpenReview: (String) -> Unit,
    onBack: () -> Unit,
) {
    composable(
        route = "$detailRoute?$dreamEntryIdArg={$dreamEntryIdArg}",
        arguments = listOf(
            navArgument(dreamEntryIdArg) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { backStackEntry ->
        DetailRoute(
            dreamEntryId = backStackEntry.arguments?.getString(dreamEntryIdArg),
            dreamRepository = dreamRepository,
            audioRepository = audioRepository,
            transcriptRepository = transcriptRepository,
            processingJobRepository = processingJobRepository,
            audioPlaybackController = audioPlaybackController,
            playAudioUseCase = playAudioUseCase,
            pauseAudioUseCase = pauseAudioUseCase,
            getAsrAvailabilityUseCase = getAsrAvailabilityUseCase,
            transcribeDreamUseCase = transcribeDreamUseCase,
            updateTranscriptUseCase = updateTranscriptUseCase,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
            onOpenReview = onOpenReview,
            onBack = onBack,
        )
    }
}

@Composable
private fun DetailRoute(
    dreamEntryId: String?,
    dreamRepository: DreamRepository,
    audioRepository: AudioRepository,
    transcriptRepository: TranscriptRepository,
    processingJobRepository: ProcessingJobRepository,
    audioPlaybackController: AudioPlaybackController,
    playAudioUseCase: PlayAudioUseCase,
    pauseAudioUseCase: PauseAudioUseCase,
    getAsrAvailabilityUseCase: GetAsrAvailabilityUseCase,
    transcribeDreamUseCase: TranscribeDreamUseCase,
    updateTranscriptUseCase: UpdateTranscriptUseCase,
    updateDreamTitleUseCase: UpdateDreamTitleUseCase,
    onOpenReview: (String) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: DetailEditorViewModel = viewModel(
        factory = DetailEditorViewModel.factory(
            dreamEntryId = dreamEntryId,
            dreamRepository = dreamRepository,
            audioRepository = audioRepository,
            transcriptRepository = transcriptRepository,
            processingJobRepository = processingJobRepository,
            audioPlaybackController = audioPlaybackController,
            playAudioUseCase = playAudioUseCase,
            pauseAudioUseCase = pauseAudioUseCase,
            getAsrAvailabilityUseCase = getAsrAvailabilityUseCase,
            transcribeDreamUseCase = transcribeDreamUseCase,
            updateTranscriptUseCase = updateTranscriptUseCase,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
        ),
    )

    DetailEditorScreen(
        viewModel = viewModel,
        onOpenReview = {
            dreamEntryId?.let(onOpenReview)
        },
        onBack = onBack,
    )
}
