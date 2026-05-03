package com.dreamquick.feature.record

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.ui.component.AppScaffold
import kotlinx.coroutines.delay

@Composable
fun RecordScreen(
    viewModel: RecordViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var handledSaveEventId by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startRecording()
        } else {
            viewModel.onRecordPermissionDenied()
        }
    }

    LaunchedEffect(uiState.saveCompletedEventId) {
        if (uiState.saveCompletedEventId > 0 && uiState.saveCompletedEventId != handledSaveEventId) {
            handledSaveEventId = uiState.saveCompletedEventId
            delay(700L)
            onSaved()
        }
    }

    AppScaffold(
        title = "录音",
        onBack = onBack,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = if (uiState.isRecording) "正在记录这段梦" else "准备开始下一条梦记录",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (uiState.isRecording) {
                    "说完再停止，系统会立刻保存。"
                } else {
                    "保持页面简单，只保留开始和保存两个动作。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (uiState.isRecording) "录音中" else "待开始",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = formatDuration(uiState.elapsedDurationMs),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    if (uiState.isBusy) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }

            uiState.permissionMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            uiState.errorMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            uiState.saveFeedbackMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Button(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        viewModel.startRecording()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                enabled = !uiState.isRecording && !uiState.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "开始录音")
            }

            Button(
                onClick = viewModel::stopRecording,
                enabled = uiState.isRecording && !uiState.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "停止并保存")
            }
        }
    }
}
