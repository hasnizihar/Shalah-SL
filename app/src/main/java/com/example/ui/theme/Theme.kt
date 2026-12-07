package com.example.ui.theme

import androidx.compose.runtime.Composable
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.ThemeMode

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    SalahSlTheme(
        themeMode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
        content = content,
    )
}
