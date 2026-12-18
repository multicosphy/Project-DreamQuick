package com.dreamquick.app.di

import android.content.Context
import android.os.SystemClock
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dreamquick.app.wake.AndroidWakeScheduler
import com.dreamquick.app.wake.ServiceRecordingController
import com.dreamquick.core.audio.MediaPlayerAudioPlaybackController
import com.dreamquick.core.audio.PlatformAudioRecorder
import com.dreamquick.core.audio.FileRecordingRecoveryStore
import com.dreamquick.core.audio.DefaultTextPostProcessor
import com.dreamquick.core.audio.RuleBasedLexiconCorrector
import com.dreamquick.core.audio.RuleBasedPunctuationRestorer
import com.dreamquick.core.audio.SherpaAssetInstaller
import com.dreamquick.core.audio.SherpaModelManager
import com.dreamquick.core.audio.SherpaOnnxAsrEngine
import com.dreamquick.core.audio.SherpaOnnxEngineConfig
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.db.DreamDatabaseMigrations
import com.dreamquick.core.database.repository.RoomAiResultRepository
import com.dreamquick.core.database.repository.RoomAiCandidateWorkflowRepository
import com.dreamquick.core.database.repository.RoomAudioRepository
import com.dreamquick.core.database.repository.RoomDreamRepository
import com.dreamquick.core.database.repository.RoomLexiconRepository
import com.dreamquick.core.database.repository.RoomProcessingJobRepository
import com.dreamquick.core.database.repository.RoomTranscriptRepository
import com.dreamquick.core.database.repository.RoomTranscriptionWorkflowRepository
import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.datastore.settings.UserPreferencesDataSource
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.domain.recorder.RecordingController
import com.dreamquick.core.domain.recorder.RecordingSession
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.app.models.ModelPack
import com.dreamquick.app.models.OfflineModels
import com.dreamquick.core.domain.inference.DreamConnections
import com.dreamquick.core.domain.inference.EmbeddingEngine
import com.dreamquick.core.embedding.MiniLmEngine
import com.dreamquick.app.transcription.TranscriptionQueue
import com.dreamquick.core.database.repository.RoomRelationRepository
import com.dreamquick.core.domain.transcript.LexiconCorrector
import com.dreamquick.core.domain.transcript.PunctuationRestorer
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.domain.usecase.ApplyLexiconCorrectionUseCase
import com.dreamquick.core.domain.usecase.ConfirmReviewUseCase
import com.dreamquick.core.domain.usecase.DeleteSourceAudioUseCase
import com.dreamquick.core.domain.usecase.GenerateAiCandidatesUseCase
import com.dreamquick.core.domain.usecase.GetAsrAvailabilityUseCase
import com.dreamquick.core.domain.usecase.GetDreamDetailStateUseCase
import com.dreamquick.core.domain.usecase.GetPendingRecordingsUseCase
import com.dreamquick.core.domain.usecase.PauseAudioUseCase
import com.dreamquick.core.domain.usecase.PlayAudioUseCase
import com.dreamquick.core.domain.usecase.StartRecordingUseCase
import com.dreamquick.core.domain.usecase.StopRecordingUseCase
import com.dreamquick.core.domain.usecase.RetryPendingRecordingUseCase
import com.dreamquick.core.domain.usecase.TranscribeDreamUseCase
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.domain.usecase.UpdateTranscriptUseCase
import com.dreamquick.core.domain.wake.WakeReminderCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val models = OfflineModels(appContext)
    private val sherpaOnnxEngineConfig = SherpaOnnxEngineConfig()
    private val sherpaAssetInstaller = SherpaAssetInstaller(
        context = appContext,
        config = sherpaOnnxEngineConfig,
        resolveDirectory = { models.directory(ModelPack.SPEECH) },
    )
    private val sherpaModelManager = SherpaModelManager(
        installer = sherpaAssetInstaller,
        config = sherpaOnnxEngineConfig,
    )

    private val database: DreamDatabase = Room.databaseBuilder(
        appContext,
        DreamDatabase::class.java,
        "dream_quick.db",
    ).addMigrations(
        DreamDatabaseMigrations.MIGRATION_4_5,
        DreamDatabaseMigrations.MIGRATION_5_6,
        DreamDatabaseMigrations.MIGRATION_6_7,
        DreamDatabaseMigrations.MIGRATION_7_8,
        DreamDatabaseMigrations.MIGRATION_8_9,
        DreamDatabaseMigrations.MIGRATION_9_10,
    ).build()
    val relations = RoomRelationRepository(database)

    private val recorderDataStore = PreferenceDataStoreFactory.create(
        produceFile = { appContext.preferencesDataStoreFile("app_settings.preferences_pb") },
    )

    val dreamRepository: DreamRepository = RoomDreamRepository(
        database = database,
        dreamEntryDao = database.dreamEntryDao(),
        dreamAudioAssetDao = database.dreamAudioAssetDao(),
    )

    val audioRepository: AudioRepository = RoomAudioRepository(
        dreamAudioAssetDao = database.dreamAudioAssetDao(),
    )

    val settingsRepository: SettingsRepository = UserPreferencesDataSource(
        dataStore = recorderDataStore,
    )

    val transcriptRepository: TranscriptRepository = RoomTranscriptRepository(
        dreamTranscriptDao = database.dreamTranscriptDao(),
    )

    val processingJobRepository: ProcessingJobRepository = RoomProcessingJobRepository(
        processingJobDao = database.processingJobDao(),
    )

    val lexiconRepository: LexiconRepository = RoomLexiconRepository(
        database = database,
        userLexiconItemDao = database.userLexiconItemDao(),
    )

    val aiResultRepository: AiResultRepository = RoomAiResultRepository(
        database = database,
        aiResultDao = database.aiResultDao(),
        dreamEntryDao = database.dreamEntryDao(),
    )

    val transcriptionWorkflowRepository = RoomTranscriptionWorkflowRepository(
        database = database,
        dreamEntryDao = database.dreamEntryDao(),
        dreamTranscriptDao = database.dreamTranscriptDao(),
        processingJobDao = database.processingJobDao(),
    )

    val aiCandidateWorkflowRepository: AiCandidateWorkflowRepository = RoomAiCandidateWorkflowRepository(
        database = database,
        aiResultDao = database.aiResultDao(),
        dreamEntryDao = database.dreamEntryDao(),
    )

    private val recordingRecoveryStore = FileRecordingRecoveryStore(appContext)
    val audioRecorder: AudioRecorder = PlatformAudioRecorder(appContext, recordingRecoveryStore)
    val audioPlaybackController: AudioPlaybackController = MediaPlayerAudioPlaybackController(appContext)
    val punctuationRestorer: PunctuationRestorer = RuleBasedPunctuationRestorer()
    val textPostProcessor: TextPostProcessor = DefaultTextPostProcessor(
        punctuationRestorer = punctuationRestorer,
    )
    val lexiconCorrector: LexiconCorrector = RuleBasedLexiconCorrector()
    val asrEngine: AsrEngine = SherpaOnnxAsrEngine(
        modelManager = sherpaModelManager,
        config = sherpaOnnxEngineConfig,
    )
    val aiPostProcessor: AiPostProcessor = LocalDreamReflectionPostProcessor()
    val wakeReminders = WakeReminderCoordinator(settingsRepository, AndroidWakeScheduler(appContext))

    val applyLexiconCorrectionUseCase = ApplyLexiconCorrectionUseCase(
        lexiconRepository = lexiconRepository,
        lexiconCorrector = lexiconCorrector,
    )

    val startRecordingUseCase = StartRecordingUseCase(
        audioRecorder = audioRecorder,
    )

    val transcriptionQueue: TranscriptionQueue by lazy {
        TranscriptionQueue(appContext, transcriptionWorkflowRepository, transcribeDreamUseCase, recordingController)
    }
    val stopRecordingUseCase = StopRecordingUseCase(
        onSaved = { id -> if (models.availableOnDisk(ModelPack.SPEECH)) transcriptionQueue.afterSave(id) },
        dreamRepository = dreamRepository,
        audioRecorder = audioRecorder,
        recoveryStore = recordingRecoveryStore,
    )

    val retryPendingRecordingUseCase = RetryPendingRecordingUseCase(
        onSaved = { id -> if (models.availableOnDisk(ModelPack.SPEECH)) transcriptionQueue.afterSave(id) },
        dreamRepository = dreamRepository,
        recoveryStore = recordingRecoveryStore,
    )

    val getPendingRecordingsUseCase = GetPendingRecordingsUseCase(
        recoveryStore = recordingRecoveryStore,
    )

    val recordingSession = RecordingSession(
        startRecording = startRecordingUseCase,
        stopRecording = stopRecordingUseCase,
        retryRecording = retryPendingRecordingUseCase,
        getPendingRecordings = getPendingRecordingsUseCase,
        elapsedRealtime = SystemClock::elapsedRealtime,
    )
    val recordingController: RecordingController = ServiceRecordingController(appContext, recordingSession)
    val connections = DreamConnections(
        repository = relations,
        recording = { recordingController.state.value.hasRecordingWork },
        open = {
            models.directory(ModelPack.SEMANTICS)?.let { modelDir ->
                object : EmbeddingEngine {
                    private val encoder = MiniLmEngine(modelDir)
                    override fun embed(text: String) = encoder.embed(text)
                    override fun tokenCount(text: String) = encoder.tokenCount(text)
                    override fun close() = encoder.close()
                }
            }
        },
    )

    val transcribeDreamUseCase = TranscribeDreamUseCase(
        dreamRepository = dreamRepository,
        audioRepository = audioRepository,
        transcriptionWorkflowRepository = transcriptionWorkflowRepository,
        asrAvailabilityProvider = sherpaModelManager,
        asrEngine = asrEngine,
        textPostProcessor = textPostProcessor,
        applyLexiconCorrectionUseCase = applyLexiconCorrectionUseCase,
    )
    val getAsrAvailabilityUseCase = GetAsrAvailabilityUseCase(
        asrAvailabilityProvider = sherpaModelManager,
    )

    val getDreamDetailStateUseCase = GetDreamDetailStateUseCase(
        textPostProcessor = textPostProcessor,
        dreamRepository = dreamRepository,
        audioRepository = audioRepository,
        transcriptRepository = transcriptRepository,
        processingJobRepository = processingJobRepository,
    )

    val generateAiCandidatesUseCase = GenerateAiCandidatesUseCase(
        transcriptRepository = transcriptRepository,
        aiCandidateWorkflowRepository = aiCandidateWorkflowRepository,
        dreamRepository = dreamRepository,
        aiPostProcessor = aiPostProcessor,
    )
    val updateTranscriptUseCase = UpdateTranscriptUseCase(
        transcriptRepository = transcriptRepository,
    )
    val updateDreamTitleUseCase = UpdateDreamTitleUseCase(
        dreamRepository = dreamRepository,
    )
    val deleteSourceAudioUseCase = DeleteSourceAudioUseCase(
        audioRepository = audioRepository,
    )

    val confirmReviewUseCase = ConfirmReviewUseCase(
        dreamRepository = dreamRepository,
        transcriptRepository = transcriptRepository,
        aiResultRepository = aiResultRepository,
    )

    val playAudioUseCase = PlayAudioUseCase(
        audioPlaybackController = audioPlaybackController,
    )

    val pauseAudioUseCase = PauseAudioUseCase(
        audioPlaybackController = audioPlaybackController,
    )
}
