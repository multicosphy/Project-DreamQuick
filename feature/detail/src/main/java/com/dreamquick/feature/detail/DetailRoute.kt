package com.dreamquick.feature.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.transcript.BackgroundTranscription
import com.dreamquick.core.domain.usecase.DeleteSourceAudioUseCase
import com.dreamquick.core.domain.usecase.GetDreamDetailStateUseCase
import com.dreamquick.core.domain.usecase.PauseAudioUseCase
import com.dreamquick.core.domain.usecase.PlayAudioUseCase

const val detailRoute = "detail"
const val writeRoute = "write"
private const val dreamEntryIdArg = "dreamEntryId"
private const val draftIdArg = "draftId"

fun createDetailRoute(dreamEntryId: String): String = "$detailRoute?$dreamEntryIdArg=$dreamEntryId"

fun createWriteRoute(draftId: String? = null): String =
    if (draftId == null) writeRoute else "$writeRoute?$draftIdArg=$draftId"

fun NavGraphBuilder.writeScreen(
    dreamRepository: DreamRepository,
    onBack: () -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(
        route = "$writeRoute?$draftIdArg={$draftIdArg}",
        arguments = listOf(navArgument(draftIdArg) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }),
    ) { entry ->
        if (!enabled()) return@composable
        val model = viewModel<WriteViewModel> {
            WriteViewModel(dreamRepository, entry.arguments?.getString(draftIdArg))
        }
        val editor by model.editor.collectAsStateWithLifecycle()
        val failed by model.failed.collectAsStateWithLifecycle()
        editor?.let { JournalEditorScreen(it, onBack) }
            ?: LoadingPage(failed, model::open, onBack)
    }
}

fun NavGraphBuilder.detailScreen(
    getDreamDetailStateUseCase: GetDreamDetailStateUseCase,
    audioPlaybackController: AudioPlaybackController,
    playAudioUseCase: PlayAudioUseCase,
    pauseAudioUseCase: PauseAudioUseCase,
    deleteSourceAudioUseCase: DeleteSourceAudioUseCase,
    dreamRepository: DreamRepository,
    transcriptionQueue: BackgroundTranscription,
    onOpenReview: (String) -> Unit,
    onManageModels: () -> Unit,
    speechAvailable: (() -> Boolean)?,
    relatedContent: @Composable (String) -> Unit,
    onBack: () -> Unit,
    enabled: () -> Boolean = { true },
) {
    composable(
        route = "$detailRoute?$dreamEntryIdArg={$dreamEntryIdArg}",
        arguments = listOf(navArgument(dreamEntryIdArg) { type = NavType.StringType }),
    ) { entry ->
        if (!enabled()) return@composable
        val id = requireNotNull(entry.arguments?.getString(dreamEntryIdArg))
        val model = viewModel<DetailEditorViewModel> {
            DetailEditorViewModel(
                id, getDreamDetailStateUseCase, audioPlaybackController, playAudioUseCase,
                pauseAudioUseCase, deleteSourceAudioUseCase, dreamRepository, transcriptionQueue,
            )
        }
        DetailEditorScreen(
            model,
            onOpenReview = { onOpenReview(id) },
            onManageModels = onManageModels,
            speechAvailable = speechAvailable,
            relatedContent = relatedContent,
            onBack = onBack,
        )
    }
}
