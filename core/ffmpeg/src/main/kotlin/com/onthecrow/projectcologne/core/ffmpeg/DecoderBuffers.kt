package com.onthecrow.projectcologne.core.ffmpeg

/**
 * The array SimpleDecoder's constructor takes: declared as non-null, but passed in empty, to be filled
 * by the constructor itself through `createInputBuffer()` and `createOutputBuffer()`.
 */
@Suppress("UNCHECKED_CAST")
internal inline fun <reified T> emptyBuffers(count: Int): Array<T> = arrayOfNulls<T>(count) as Array<T>
