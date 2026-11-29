package com.onthecrow.projectcologne.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

interface NavigationProvider {
    @Composable
    fun Navigation(modifier: Modifier)
}
