package com.dreamquick.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr

/** Compatibility entry point only. Never query or display previous dreams before authentication. */
@Composable
fun HomeScreen(
    onOpenRecord: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    AppScaffold(
        title = tr("梦境速记", "DreamQuick"),
        actions = {
            TextButton(onClick = onOpenSettings) { Text(tr("设置", "Settings")) }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(onClick = onOpenRecord) { Text(tr("录音", "Record")) }
            TextButton(onClick = onOpenHistory) { Text(tr("梦记", "Journal")) }
        }
    }
}
