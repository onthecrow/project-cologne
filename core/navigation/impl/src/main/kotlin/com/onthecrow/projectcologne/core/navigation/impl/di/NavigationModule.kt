package com.onthecrow.projectcologne.core.navigation.impl.di

import com.onthecrow.projectcologne.core.navigation.NavigationProvider
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.navigation.impl.NavigationProviderImpl
import com.onthecrow.projectcologne.core.navigation.impl.NavigatorImpl
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module

/** The first screen of the back stack; `:app` provides a `Destination` under this qualifier. */
val StartDestination = named("StartDestination")

val navigationModule = module {
    single { NavigatorImpl() } binds arrayOf(Navigator::class)
    single<NavigationProvider> {
        NavigationProviderImpl(
            navigator = get(),
            entries = getAll(),
            startDestination = get(StartDestination),
        )
    }
}
