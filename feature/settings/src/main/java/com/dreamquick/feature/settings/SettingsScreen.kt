package com.dreamquick.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun SettingsScreen(
    onOpenLexicon: () -> Unit,
    onBack: () -> Unit,
) {
    AppScaffold(
        title = "设置",
        onBack = onBack,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "当前只开放会直接影响转写质量的设置。",
                style = MaterialTheme.typography.titleMedium,
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "用户词表",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "维护常见错词、口语变体和专有名词，只影响之后的新转写。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenLexicon,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "进入用户词表")
                    }
                }
            }
        }
    }
}
