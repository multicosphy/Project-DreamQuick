package com.dreamquick.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

/** UI locale is independent of the language spoken or written in a dream. */
@Composable
@ReadOnlyComposable
fun tr(zh: String, en: String): String =
    if (LocalConfiguration.current.locales[0].language == "zh") zh else en
