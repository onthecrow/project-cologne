package com.onthecrow.projectcologne.library.data

import android.util.Log
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import com.onthecrow.projectcologne.library.domain.PinnedMediaSource
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal class MediaFileRepositoryImpl(
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val documentDataSource: DocumentDataSource,
    private val pinnedMediaSource: PinnedMediaSource?,
    private val dispatchersProvider: DispatchersProvider,
) : MediaFileRepository {

    override fun observeMediaFiles(type: MediaType): Flow<List<MediaFile>> =
        combine(pinnedMediaFiles(type), mediaStoreDataSource.observe(type)) { pinned, stored -> pinned + stored }
            .flowOn(dispatchersProvider.io)

    override suspend fun resolveMediaFile(uri: String, mimeType: String?): MediaFile =
        withContext(dispatchersProvider.io) { documentDataSource.resolve(uri, mimeType) }

    /** The pinned files never stand in the way of the device's own. */
    private fun pinnedMediaFiles(type: MediaType): Flow<List<MediaFile>> = flow {
        val files = try {
            pinnedMediaSource?.mediaFiles(type).orEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(TAG, "Can't list the pinned $type files", error)
            emptyList()
        }
        emit(files)
    }

    private companion object {
        const val TAG = "MediaFileRepository"
    }
}
