package com.dreamquick.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr

@Composable
fun SettingsScreen(
    onOpenWake: () -> Unit,
    onOpenLexicon: () -> Unit,
    onBack: () -> Unit,
    onOpenStorage: () -> Unit,
    languageTag: String,
    onLanguageChange: (String) -> Unit,
    lockEnabled: Boolean,
    onLockChange: (Boolean) -> Unit,
) {
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    val language = when (languageTag.substringBefore('-')) {
        "zh" -> "zh-CN"
        "en" -> "en"
        else -> ""
    }
    val languages = listOf("" to tr("跟随系统", "System default"), "zh-CN" to "简体中文", "en" to "English")
    if (showLanguages) {
        AlertDialog(
            onDismissRequest = { showLanguages = false },
            title = { Text(tr("界面语言", "App language")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    languages.forEach { (tag, name) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 54.dp).selectable(
                                selected = tag == language,
                                role = Role.RadioButton,
                                onClick = {
                                    showLanguages = false
                                    if (tag != language) onLanguageChange(tag)
                                },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            RadioButton(selected = tag == language, onClick = null)
                            Text(name)
                        }
                    }
                    Text(
                        tr("梦记会保留原来的语言。", "Your entries stay in their original language."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showLanguages = false }) { Text(tr("取消", "Cancel")) } },
        )
    }
    AppScaffold(title = tr("设置", "Settings"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            GroupLabel(tr("记录", "Capture"))
            SettingsRow(
                title = tr("晨间提醒", "Morning reminder"),
                detail = tr("每天定时，或跟随手机闹钟", "At a set time or with your next alarm"),
                onClick = onOpenWake,
            ) { Icon(Icons.Outlined.Notifications, contentDescription = null) }
            SettingsRow(
                title = tr("我的词表", "Personal dictionary"),
                detail = tr("记住容易听错的人名和地名", "Correct names and places in future transcripts"),
                onClick = onOpenLexicon,
            ) { Icon(Icons.Outlined.Edit, contentDescription = null) }
            GroupLabel(tr("隐私与存储", "Privacy and storage"))
            SettingsRow(
                title = tr("梦记锁", "Journal lock"),
                detail = tr("翻阅前验证身份。随时可以记新梦。", "Unlock to read. You can always start a new entry."),
                onClick = { onLockChange(!lockEnabled) },
                checked = lockEnabled,
            ) { Icon(Icons.Outlined.Lock, contentDescription = null) }
            SettingsRow(
                title = tr("离线模型和存储", "Offline models and storage"),
                detail = tr("查看模型与录音占用的空间", "Manage models and check recording size"),
                onClick = onOpenStorage,
            ) { SettingGlyph(globe = false) }
            GroupLabel(tr("显示", "Display"))
            SettingsRow(
                title = tr("界面语言", "App language"),
                detail = languages.first { it.first == language }.second,
                onClick = { showLanguages = true },
            ) { SettingGlyph(globe = true) }
            Text(
                tr("录音与文字只留在这台手机上。", "Recordings and text stay on this phone."),
                modifier = Modifier.padding(top = 28.dp, bottom = 32.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupLabel(label: String) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun SettingsRow(
    title: String,
    detail: String,
    onClick: () -> Unit,
    checked: Boolean? = null,
    icon: @Composable () -> Unit,
) {
    val action = if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
    else Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() })
    Row(
        modifier = Modifier.fillMaxWidth().then(action).padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked == null) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Switch(checked = checked, onCheckedChange = null)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
}

@Composable
private fun SettingGlyph(globe: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = Stroke(width = 1.6f * u)
        if (globe) {
            drawCircle(ink, radius = 9 * u, style = stroke)
            drawOval(ink, Offset(8 * u, 3 * u), Size(8 * u, 18 * u), style = stroke)
            drawLine(ink, Offset(3 * u, 12 * u), Offset(21 * u, 12 * u), stroke.width)
        } else {
            drawOval(ink, Offset(4 * u, 3 * u), Size(16 * u, 6 * u), style = stroke)
            for (x in listOf(4, 20)) drawLine(ink, Offset(x * u, 6 * u), Offset(x * u, 18 * u), stroke.width)
            for (y in listOf(9, 15)) drawArc(
                ink, 0f, 180f, false, Offset(4 * u, y * u), Size(16 * u, 6 * u), style = stroke,
            )
        }
    }
}
