package com.dreamquick.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.dreamquick.app.DreamQuickApp
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.domain.usecase.UpdateTranscriptUseCase
import com.dreamquick.feature.detail.createDetailRoute
import com.dreamquick.feature.detail.detailScreen
import com.dreamquick.feature.history.historyScreen
import com.dreamquick.feature.history.historyRoute
import com.dreamquick.feature.home.homeRoute
import com.dreamquick.feature.home.homeScreen
import com.dreamquick.feature.record.recordRoute
import com.dreamquick.feature.record.recordScreen
import com.dreamquick.feature.review.createReviewRoute
import com.dreamquick.feature.review.reviewScreen
import com.dreamquick.feature.settings.lexiconRoute
import com.dreamquick.feature.settings.lexiconScreen
import com.dreamquick.feature.settings.settingsRoute
import com.dreamquick.feature.settings.settingsScreen

@Composable
fun AppNavHost() {
    val app = LocalContext.current.applicationContext as DreamQuickApp
    val container = app.container
    val navController = rememberNavController()
    val updateTranscriptUseCase = UpdateTranscriptUseCase(container.transcriptRepository)
    val updateDreamTitleUseCase = UpdateDreamTitleUseCase(container.dreamRepository)

    NavHost(
        navController = navController,
        startDestination = homeRoute,
    ) {
        homeScreen(
            dreamRepository = container.dreamRepository,
            onOpenRecord = { navController.navigate(recordRoute) },
            onOpenHistory = { navController.navigate(historyRoute) },
            onOpenSettings = { navController.navigate(settingsRoute) },
            onOpenDetail = { dreamEntryId ->
                navController.navigate(createDetailRoute(dreamEntryId))
            },
        )
        recordScreen(
            startRecordingUseCase = container.startRecordingUseCase,
            stopRecordingUseCase = container.stopRecordingUseCase,
            onBack = { navController.popBackStack() },
            onSaved = {
                navController.navigate(historyRoute) {
                    popUpTo(recordRoute) { inclusive = true }
                }
            },
        )
        historyScreen(
            dreamRepository = container.dreamRepository,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
            onBack = { navController.popBackStack() },
            onOpenDetail = { dreamEntryId ->
                navController.navigate(createDetailRoute(dreamEntryId))
            },
        )
        detailScreen(
            dreamRepository = container.dreamRepository,
            audioRepository = container.audioRepository,
            transcriptRepository = container.transcriptRepository,
            processingJobRepository = container.processingJobRepository,
            audioPlaybackController = container.audioPlaybackController,
            playAudioUseCase = container.playAudioUseCase,
            pauseAudioUseCase = container.pauseAudioUseCase,
            getAsrAvailabilityUseCase = container.getAsrAvailabilityUseCase,
            transcribeDreamUseCase = container.transcribeDreamUseCase,
            updateTranscriptUseCase = updateTranscriptUseCase,
            updateDreamTitleUseCase = updateDreamTitleUseCase,
            onOpenReview = { dreamEntryId ->
                navController.navigate(createReviewRoute(dreamEntryId))
            },
            onBack = { navController.popBackStack() },
        )
        reviewScreen(
            dreamRepository = container.dreamRepository,
            transcriptRepository = container.transcriptRepository,
            aiResultRepository = container.aiResultRepository,
            generateAiCandidatesUseCase = container.generateAiCandidatesUseCase,
            confirmReviewUseCase = container.confirmReviewUseCase,
            onBack = { navController.popBackStack() },
        )
        settingsScreen(
            onOpenLexicon = { navController.navigate(lexiconRoute) },
            onBack = { navController.popBackStack() },
        )
        lexiconScreen(
            lexiconRepository = container.lexiconRepository,
            onBack = { navController.popBackStack() },
        )
    }
}
