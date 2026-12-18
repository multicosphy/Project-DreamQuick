package com.dreamquick.feature.record

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.dreamquick.core.domain.recorder.RecordingPhase
import com.dreamquick.core.ui.theme.DreamTheme

@Preview(name = "Night", locale = "zh-rCN", widthDp = 390, heightDp = 844)
@Preview(name = "Wide", locale = "en", widthDp = 800, heightDp = 360)
@Composable
private fun CapturePreview() {
    DreamTheme { CaptureSurface() }
}

@Preview(name = "Recording", locale = "zh-rCN", widthDp = 390, heightDp = 844)
@Preview(name = "Large type", locale = "en", fontScale = 1.6f, widthDp = 320, heightDp = 620)
@Composable
private fun RecordingPreview() {
    DreamTheme {
        CaptureSurface(
            state = RecordUiState(
                phase = RecordingPhase.RECORDING, isRecording = true,
                elapsedDurationMs = 26_000L, isBusy = false,
            ),
            level = .46f,
        )
    }
}
