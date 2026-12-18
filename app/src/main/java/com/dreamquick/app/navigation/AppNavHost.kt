package com.dreamquick.app.navigation

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dreamquick.app.DreamQuickApp
import com.dreamquick.app.connections.RelatedPassages
import com.dreamquick.app.connections.SemanticResults
import com.dreamquick.app.models.StorageScreen
import com.dreamquick.app.models.ModelPack
import com.dreamquick.app.privacy.PrivacyGate
import com.dreamquick.app.privacy.rememberPrivacyLock
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.feature.detail.createDetailRoute
import com.dreamquick.feature.detail.createWriteRoute
import com.dreamquick.feature.detail.detailScreen
import com.dreamquick.feature.detail.writeRoute
import com.dreamquick.feature.detail.writeScreen
import com.dreamquick.feature.history.historyScreen
import com.dreamquick.feature.history.historyRoute
import com.dreamquick.feature.record.recordRoute
import com.dreamquick.feature.record.captureScreen
import com.dreamquick.feature.review.createReviewRoute
import com.dreamquick.feature.review.reviewScreen
import com.dreamquick.feature.settings.lexiconRoute
import com.dreamquick.feature.settings.lexiconScreen
import com.dreamquick.feature.settings.settingsRoute
import com.dreamquick.feature.settings.settingsScreen
import com.dreamquick.feature.wake.wakeRoute
import com.dreamquick.feature.wake.wakeScreen

private const val storageRoute = "storage"

@Composable
fun AppNavHost(wakeRecordRequest: Int = 0) {
    val activity = LocalContext.current as AppCompatActivity
    val container = (activity.application as DreamQuickApp).container
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route?.substringBefore('?')
    val privacy = rememberPrivacyLock()
    // A newly composed draft may be written without a challenge. Once backgrounded
    // or restored it becomes private, even if it never received a final title.
    val freshDraft = remember { mutableStateOf<Pair<NavBackStackEntry, Int>?>(null) }
    LaunchedEffect(current, privacy.lockEpoch) {
        val ticket = freshDraft.value
        if (ticket != null && (ticket.first !== current || ticket.second != privacy.lockEpoch)) {
            freshDraft.value = null
        }
    }
    fun canWrite() = privacy.isUnlocked || freshDraft.value?.let { (entry, epoch) ->
        epoch == privacy.lockEpoch && entry === nav.currentBackStackEntry &&
            entry.arguments?.getString("draftId") == null
    } == true
    val privateScreen = route?.let {
        it != recordRoute && !(it == writeRoute && canWrite())
    }
    val view = LocalView.current
    val lightPage = route != null && route != recordRoute && !isSystemInDarkTheme()
    SideEffect {
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = lightPage
            isAppearanceLightNavigationBars = lightPage
        }
    }

    fun home() {
        if (nav.currentDestination?.route != recordRoute) {
            // Keep an in-progress private review on the back stack until its owner unlocks it.
            nav.navigate(recordRoute) { launchSingleTop = true }
        }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val write: () -> Unit = {
        nav.navigate(createWriteRoute()) { launchSingleTop = true }
        freshDraft.value = nav.currentBackStackEntry?.let { it to privacy.lockEpoch }
    }
    val openDetail: (String) -> Unit = { id ->
        privacy.open { nav.navigate(createDetailRoute(id)) }
    }
    val storage: () -> Unit = { privacy.open { nav.navigate(storageRoute) } }

    LaunchedEffect(privacy.isUnlocked) {
        val player = container.audioPlaybackController
        if (!privacy.isUnlocked && player.stateFlow().value.playbackState == PlaybackState.PLAYING) player.pause()
    }
    LaunchedEffect(wakeRecordRequest) {
        if (wakeRecordRequest > 0) home()
    }

    PrivacyGate(privacy, privateScreen, ::home) {
        // Do not keep sensitive destinations rendered behind a transition to the public recorder.
        NavHost(
            navController = nav, startDestination = recordRoute,
            enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
        ) {
            captureScreen(
                recordingController = container.recordingController,
                protectRecovery = privacy::open,
                unlocked = { privacy.isUnlocked },
                onWrite = write,
                onOpenHistory = { privacy.open { nav.navigate(historyRoute) } },
                onOpenSettings = { privacy.open { nav.navigate(settingsRoute) } },
            )
            writeScreen(container.dreamRepository, onBack = back, enabled = ::canWrite)
            historyScreen(
                enabled = { privacy.isUnlocked },
                dreamRepository = container.dreamRepository,
                updateDreamTitleUseCase = container.updateDreamTitleUseCase,
                onBack = back, onOpenDetail = openDetail,
                semanticResults = if (container.models.enginesIncluded) {
                    { query -> SemanticResults(query, container.connections, openDetail, storage) }
                } else null,
                onWrite = write,
                onOpenDraft = { id -> privacy.open { nav.navigate(createWriteRoute(id)) } },
            )
            detailScreen(
                enabled = { privacy.isUnlocked },
                getDreamDetailStateUseCase = container.getDreamDetailStateUseCase,
                audioPlaybackController = container.audioPlaybackController,
                playAudioUseCase = container.playAudioUseCase,
                pauseAudioUseCase = container.pauseAudioUseCase,
                deleteSourceAudioUseCase = container.deleteSourceAudioUseCase,
                dreamRepository = container.dreamRepository,
                transcriptionQueue = container.transcriptionQueue,
                relatedContent = {
                    RelatedPassages(it, container.connections, container.relations, openDetail, storage, container.models.enginesIncluded)
                },
                speechAvailable = if (container.models.enginesIncluded) {
                    { container.models.availableOnDisk(ModelPack.SPEECH) }
                } else null,
                onOpenReview = { nav.navigate(createReviewRoute(it)) },
                onManageModels = storage,
                onBack = back,
            )
            reviewScreen(
                enabled = { privacy.isUnlocked },
                dreamRepository = container.dreamRepository,
                transcriptRepository = container.transcriptRepository,
                aiResultRepository = container.aiResultRepository,
                generateAiCandidatesUseCase = container.generateAiCandidatesUseCase,
                confirmReviewUseCase = container.confirmReviewUseCase,
                onBack = back,
            )
            settingsScreen(
                enabled = { privacy.isUnlocked },
                onOpenWake = { nav.navigate(wakeRoute) },
                onOpenLexicon = { nav.navigate(lexiconRoute) },
                onBack = back, onOpenStorage = storage,
                languageTag = { AppCompatDelegate.getApplicationLocales().toLanguageTags() },
                onLanguageChange = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it)) },
                lockEnabled = { privacy.enabled }, onLockChange = privacy::requestLockChange,
            )
            composable(storageRoute) { if (privacy.isUnlocked) StorageScreen(container.models, container.relations, back) }
            wakeScreen(reminders = container.wakeReminders, onBack = back, enabled = { privacy.isUnlocked })
            lexiconScreen(lexiconRepository = container.lexiconRepository, onBack = back, enabled = { privacy.isUnlocked })
        }
    }
}
