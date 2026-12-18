package com.dreamquick.feature.record

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.domain.recorder.RecordingPhase
import com.dreamquick.core.ui.R
import com.dreamquick.core.ui.component.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val Ivory = Color(0xFFFFF7E8)
private val Mist = Color(0xFFD4E1EA)
private val Candle = Color(0xFFFFDB9E)
private val Ink = Color(0xFF081529)
private val textShadow = Shadow(Ink.copy(alpha = .95f), blurRadius = 12f)

/** Same target and hand position before, during and after a take. */
@Composable
fun CaptureSurface(
    state: RecordUiState = RecordUiState(isBusy = false, canStart = true),
    level: Float = 0f,
    saved: Boolean = false,
    onPrimary: () -> Unit = {},
    onWrite: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDiscard: () -> Unit = {},
    onRecovery: () -> Unit = {},
    onAppSettings: () -> Unit = {},
) {
    val active = state.isRecording
    val transitioning = state.phase != RecordingPhase.IDLE && !active
    val label = when {
        active -> tr("停止并保存", "Stop and save")
        state.phase == RecordingPhase.SAVING -> tr("保存中…", "Saving…")
        state.phase == RecordingPhase.STARTING -> tr("正在打开麦克风…", "Starting…")
        state.phase == RecordingPhase.RECOVERING -> tr("正在恢复…", "Recovering…")
        state.canRetryRecoveryCheck -> tr("重新检查录音", "Check recordings")
        else -> tr("点按录音", "Tap to record")
    }
    val enabled = state.canStart || active || state.canRetryRecoveryCheck
    val action = if (state.canRetryRecoveryCheck && !active) onRecovery else onPrimary
    Box(Modifier.fillMaxSize().background(Ink)) {
        Image(
            painter = painterResource(R.drawable.lake_night),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            // Keep the water line at 65.5% of the viewport even on wide devices.
            alignment = BiasAlignment(0f, .31f),
        )
        LakeReflection(
            modifier = Modifier.matchParentSize(),
            level = if (active) level else 0f,
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color.Transparent, .74f to Color.Transparent, 1f to Ink.copy(alpha = .65f)),
            ),
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val compact = maxWidth > maxHeight * 1.25f
            val moon = minOf(maxWidth * .36f, maxHeight * .215f).coerceIn(104.dp, 168.dp)
            val ready = !active && !transitioning
            if (compact) {
                Row(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Masthead(ready, onOpenSettings)
                        CaptureNotice(state, onRecovery, onAppSettings)
                        Footer(state, onWrite, onOpenHistory, onDiscard)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        MoonAction(state, saved, moon, label, enabled, action)
                    }
                }
            } else {
                val beforeMoon = (maxHeight * .42f - moon / 2f - 126.dp).coerceAtLeast(18.dp)
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                        .padding(top = 16.dp, bottom = (maxHeight * .055f).coerceIn(16.dp, 64.dp)),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Masthead(ready, onOpenSettings)
                        Spacer(Modifier.height(beforeMoon))
                        MoonAction(state, saved, moon, label, enabled, action)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CaptureNotice(state, onRecovery, onAppSettings)
                        Footer(state, onWrite, onOpenHistory, onDiscard)
                    }
                }
            }
        }
    }
}

@Composable
private fun Masthead(enabled: Boolean, onOpenSettings: () -> Unit) {
    val settings = tr("设置", "Settings")
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LakeIcon(LakeMark.Moonrise, 28.dp, Candle)
        Spacer(Modifier.width(12.dp))
        Text(
            text = tr("梦境速记", "DreamQuick"),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium.copy(
                color = Ivory, fontSize = 24.sp, lineHeight = 32.sp, shadow = textShadow,
                letterSpacing = if (tr("zh", "en") == "zh") 3.sp else .4.sp,
            ),
        )
        if (enabled) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.semantics { contentDescription = settings }) {
                LakeIcon(LakeMark.Settings, 24.dp, Mist)
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun MoonAction(
    state: RecordUiState, saved: Boolean, moon: Dp, label: String,
    enabled: Boolean, onPrimary: () -> Unit,
) {
    val isChinese = tr("zh", "en") == "zh"
    val date by produceState(initialValue = LocalDate.now()) {
        while (true) {
            delay(60_000L)
            value = LocalDate.now()
        }
    }
    val formatted = remember(date, isChinese) {
        date.format(
            if (isChinese) DateTimeFormatter.ofPattern("M月d日  ·  EEEE", Locale.SIMPLIFIED_CHINESE)
            else DateTimeFormatter.ofPattern("EEE  ·  MMMM d", Locale.ENGLISH),
        )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.heightIn(min = 42.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            if (state.isRecording) {
                Box(Modifier.size(7.dp).background(Candle, CircleShape))
                Text(
                    text = formatDuration(state.elapsedDurationMs),
                    style = TextStyle(fontFeatureSettings = "tnum", color = Ivory, fontSize = 32.sp, letterSpacing = 2.sp),
                )
            } else {
                Spacer(Modifier.width(23.dp).height(1.dp).background(Candle.copy(alpha = .42f)))
                Text(
                    text = formatted, color = Mist, fontSize = 15.sp,
                    modifier = Modifier.weight(1f, fill = false),
                    textAlign = TextAlign.Center, style = TextStyle(shadow = textShadow),
                    letterSpacing = if (isChinese) 1.2.sp else .6.sp,
                )
                Spacer(Modifier.width(23.dp).height(1.dp).background(Candle.copy(alpha = .42f)))
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(moon), contentAlignment = Alignment.Center) {
            MoonDisc(Modifier.matchParentSize(), state.isRecording)
            LakeIcon(if (state.isRecording) LakeMark.Stop else LakeMark.Mic, moon * .30f, Color(0xFF162A41))
            Box(
                Modifier.matchParentSize().clip(CircleShape)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onPrimary)
                    .semantics { contentDescription = label },
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (saved && !state.isRecording) tr("已保存", "Saved") else label,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium.copy(
                color = if (saved) Candle else Ivory, fontWeight = FontWeight.Medium, shadow = textShadow,
                fontSize = 18.sp, lineHeight = 25.sp, letterSpacing = if (isChinese) 2.sp else .4.sp,
            ),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CaptureNotice(state: RecordUiState, onRecovery: () -> Unit, onAppSettings: () -> Unit) {
    val pending = state.pendingRecoveryId != null || state.unreadableRecoveryCount > 0 || state.canRetryRecoveryCheck
    val message = when {
        state.isRecording && state.errorMessage != null -> tr("未能停止录音，请再试一次。", "Couldn't stop recording. Try again.")
        state.isRecording && state.elapsedDurationMs >= 600_000L -> tr(
            "超过 10 分钟，仍可保存录音，暂不支持转写。",
            "You can save audio over 10 minutes, but it can't be transcribed.",
        )
        state.isRecording || state.isBusy -> null
        state.permissionMessage != null -> tr(
            "请在系统设置里允许使用麦克风，也可以先写下来。",
            "Allow microphone access in Settings, or write instead.",
        )
        state.canRetryRecoveryCheck -> tr("暂时无法检查录音。", "Couldn't check recordings.")
        state.errorMessage != null && pending -> tr("有录音待处理，文件已保留。", "There are recordings to recover.")
        state.errorMessage != null -> tr(
            "录音未完成，请检查麦克风和可用空间。",
            "Recording didn't finish. Check the microphone and free space.",
        )
        else -> null
    }
    if (message == null && (!pending || state.isRecording || state.isBusy)) return
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Ink.copy(alpha = .76f), MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (message != null) {
            Text(
                message, color = Ivory, textAlign = TextAlign.Center, fontSize = 14.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (state.permissionMessage != null && !state.isRecording) {
            TextButton(onClick = onAppSettings) { Text(tr("打开系统设置", "Open settings"), color = Candle) }
        }
        if (pending && !state.isRecording && !state.isBusy) {
            TextButton(onClick = onRecovery) {
                Text(tr("检查上次的录音", "Check previous recordings"), color = Candle)
            }
        }
    }
}

@Composable
private fun Footer(state: RecordUiState, onWrite: () -> Unit, onHistory: () -> Unit, onDiscard: () -> Unit) {
    Row(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (state.isRecording) {
            TextButton(onClick = onDiscard) { Text(tr("放弃录音", "Discard recording"), color = Mist, fontSize = 16.sp) }
        } else if (state.phase == RecordingPhase.IDLE) {
            FooterAction(LakeMark.Write, tr("写下来", "Write"), onWrite, Modifier.weight(1f))
            Spacer(Modifier.width(1.dp).height(20.dp).background(Mist.copy(alpha = .28f)))
            FooterAction(LakeMark.Journal, tr("梦记", "Journal"), onHistory, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FooterAction(mark: LakeMark, title: String, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LakeIcon(mark, 22.dp, Mist)
        Text(title, color = Ivory, fontSize = 17.sp, letterSpacing = .8.sp, style = TextStyle(shadow = textShadow))
    }
}
