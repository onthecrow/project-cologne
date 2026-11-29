package com.onthecrow.projectcologne.core.navigation.impl

import com.onthecrow.projectcologne.core.navigation.Destination
import com.onthecrow.projectcologne.core.navigation.Navigator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

internal class NavigatorImpl : Navigator {

    private val navigationCommands = Channel<NavigationCommand>(Channel.BUFFERED)
    val commands = navigationCommands.receiveAsFlow()

    override fun navigate(destination: Destination) {
        navigationCommands.trySend(NavigationCommand.To(destination = destination))
    }

    override fun navigateBack() {
        navigationCommands.trySend(NavigationCommand.Back)
    }
}
