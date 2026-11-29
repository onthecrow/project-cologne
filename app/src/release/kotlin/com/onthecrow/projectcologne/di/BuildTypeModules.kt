package com.onthecrow.projectcologne.di

import org.koin.core.module.Module

/** Release builds have no debug overlay and no bundled samples; see the debug source set. */
val buildTypeModules: List<Module> = emptyList()
