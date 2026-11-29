package com.onthecrow.projectcologne.core.navigation

interface Navigator {
    fun navigate(destination: Destination)
    fun navigateBack()
}
