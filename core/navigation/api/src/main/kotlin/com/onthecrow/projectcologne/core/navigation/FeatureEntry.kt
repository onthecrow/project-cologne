package com.onthecrow.projectcologne.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import kotlin.reflect.KClass

/** A screen registered in the navigation host. Features add theirs with [registerScreen]. */
interface FeatureEntry<T : Destination> {
    val keyClass: KClass<T>
    val serializer: KSerializer<T>
    val content: @Composable (T, Modifier) -> Unit
}

/**
 * Registers the screen of [T] from a feature's Koin module:
 *
 * ```
 * registerScreen<LibraryDestination> { destination, modifier -> ... }
 * ```
 */
inline fun <reified T : Destination> Module.registerScreen(
    noinline content: @Composable (T, Modifier) -> Unit,
) {
    val entry = object : FeatureEntry<T> {
        override val keyClass: KClass<T> = T::class
        override val serializer: KSerializer<T> = serializer<T>()
        override val content: @Composable (T, Modifier) -> Unit = content
    }
    // One definition per destination: the qualifier keeps them from overriding each other.
    single<FeatureEntry<*>>(named(checkNotNull(T::class.qualifiedName))) { entry }
}
