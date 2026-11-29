package com.onthecrow.projectcologne.core.coroutines.di

import com.onthecrow.projectcologne.core.coroutines.ApplicationScopeProvider
import com.onthecrow.projectcologne.core.coroutines.DefaultApplicationScopeProvider
import com.onthecrow.projectcologne.core.coroutines.DefaultDispatchersProvider
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import org.koin.dsl.module

val coroutinesModule = module {
    single<DispatchersProvider> { DefaultDispatchersProvider }
    single<ApplicationScopeProvider> { DefaultApplicationScopeProvider(get()) }
}
