package com.onthecrow.projectcologne.core.navigation.impl

import com.onthecrow.projectcologne.core.navigation.Destination

internal sealed interface NavigationCommand {
    data class To(val destination: Destination) : NavigationCommand
    data object Back : NavigationCommand
}
