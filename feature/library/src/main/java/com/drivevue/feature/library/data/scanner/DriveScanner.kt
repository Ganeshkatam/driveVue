package com.drivevue.feature.library.data.scanner

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveApiException
import com.drivevue.core.network.drive.DriveApiService
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.core.network.drive.model.DriveChangeDto
import com.drivevue.core.network.drive.model.DriveFileDto
import com.drivevue.core.network.drive.model.SharedDriveDto
import com.drivevue.feature.library.data.mapper.DriveFileMapper
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.model.SharedDrive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import java.io.IOException
import javax.inject.Inject

/**
 * Discovers accessible video files across My Drive and Shared Drives.
 *
 * Handles sequential `nextPageToken` pagination, repeated-token loop protection,
 * `incompleteSearch` recovery via scoped per-drive discovery, deduplication by Drive file ID,
 * bounded exponential backoff retries, and coroutine cancellation propagation.
 */
class DriveScanner @Inject constructor(
    private val driveApiService: DriveApiService,
    private val tokenProvider: DriveAccessTokenProvider,
    private val errorHandler: DriveErrorHandler = DriveErrorHandler(),
    private val retryPolicy: RetryPolicy = RetryPolicy(errorHandler = errorHandler),
    private val mapper: DriveFileMapper = DriveFileMapper()
) {

    fun scanLibrary(discoverSharedDrivesExplicitly: Boolean = false): Flow<DriveScanProgress> = flow {
        emit(DriveScanProgress.ValidatingAuth)

        val token = tokenProvider.getAccessToken()?.takeIf { it.isNotBlank() }
        if (token == null) {
            val authError = errorHandler.handleAndClassify(
                IOException("Google Drive authorization unavailable")
            )
            emit(DriveScanProgress.Failed(authError))
            return@flow
        }

        val deduplicatedVideos = LinkedHashMap<String, DriveVideo>()
        var duplicatesSkipped = 0
        var sharedDrivesDiscovered = 0
        var usedScopedRecovery = false

        try {
            if (discoverSharedDrivesExplicitly) {
                usedScopedRecovery = true
                sharedDrivesDiscovered = executeScopedScan(
                    collector = this,
                    deduplicatedVideos = deduplicatedVideos,
                    onDuplicateSkipped = { duplicatesSkipped++ }
                )
            } else {
                val primaryIncomplete = paginateScope(
                    collector = this,
                    scopeName = "allDrives",
                    corpora = CORPORA_ALL_DRIVES,
                    driveId = null,
                    includeItemsFromAllDrives = true,
                    deduplicatedVideos = deduplicatedVideos,
                    onDuplicateSkipped = { duplicatesSkipped++ }
                )

                if (primaryIncomplete) {
                    usedScopedRecovery = true
                    emit(DriveScanProgress.RecoveringIncompleteSearch(deduplicatedVideos.size))
                    sharedDrivesDiscovered = executeScopedScan(
                        collector = this,
                        deduplicatedVideos = deduplicatedVideos,
                        onDuplicateSkipped = { duplicatesSkipped++ }
                    )
                } else {
                    sharedDrivesDiscovered = deduplicatedVideos.values
                        .mapNotNull { it.driveId }
                        .distinct()
                        .size
                }
            }

            currentCoroutineContext().ensureActive()

            emit(
                DriveScanProgress.Completed(
                    videos = deduplicatedVideos.values.toList(),
                    sharedDrivesDiscovered = sharedDrivesDiscovered,
                    duplicatesSkipped = duplicatesSkipped,
                    usedScopedRecovery = usedScopedRecovery
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiException: DriveApiException) {
            emit(DriveScanProgress.Failed(apiException.error))
        } catch (throwable: Throwable) {
            val classified = errorHandler.handleAndClassify(throwable)
            emit(DriveScanProgress.Failed(classified))
        }
    }

    private suspend fun executeScopedScan(
        collector: FlowCollector<DriveScanProgress>,
        deduplicatedVideos: LinkedHashMap<String, DriveVideo>,
        onDuplicateSkipped: () -> Unit
    ): Int {
        // 1. Scan user's My Drive and shared-with-me files
        val userIncomplete = paginateScope(
            collector = collector,
            scopeName = "My Drive",
            corpora = CORPORA_USER,
            driveId = null,
            includeItemsFromAllDrives = false,
            deduplicatedVideos = deduplicatedVideos,
            onDuplicateSkipped = onDuplicateSkipped
        )
        if (userIncomplete) {
            throw DriveApiException(
                DriveError.IncompleteSearch("My Drive search reported incomplete results")
            )
        }

        // 2. Explicitly discover accessible Shared Drives
        val sharedDrives = fetchAllSharedDrives()
        collector.emit(DriveScanProgress.DiscoveringSharedDrives(sharedDrives.size))

        // 3. Scan each Shared Drive individually
        sharedDrives.forEachIndexed { index, drive ->
            currentCoroutineContext().ensureActive()
            collector.emit(
                DriveScanProgress.ScanningSharedDrive(
                    driveName = drive.name,
                    driveIndex = index + 1,
                    totalDrives = sharedDrives.size,
                    discoveredCount = deduplicatedVideos.size
                )
            )

            val driveIncomplete = paginateScope(
                collector = collector,
                scopeName = drive.name,
                corpora = CORPORA_DRIVE,
                driveId = drive.id,
                includeItemsFromAllDrives = true,
                deduplicatedVideos = deduplicatedVideos,
                onDuplicateSkipped = onDuplicateSkipped
            )
            if (driveIncomplete) {
                throw DriveApiException(
                    DriveError.IncompleteSearch("Shared Drive '${drive.name}' reported incomplete results")
                )
            }
        }

        return sharedDrives.size
    }

    private suspend fun paginateScope(
        collector: FlowCollector<DriveScanProgress>,
        scopeName: String,
        corpora: String,
        driveId: String?,
        includeItemsFromAllDrives: Boolean,
        deduplicatedVideos: LinkedHashMap<String, DriveVideo>,
        onDuplicateSkipped: () -> Unit
    ): Boolean {
        var pageToken: String? = null
        val seenTokens = mutableSetOf<String>()
        var pageNumber = 0
        var sawIncompleteSearch = false

        while (true) {
            currentCoroutineContext().ensureActive()
            pageNumber++

            collector.emit(
                DriveScanProgress.ScanningPage(
                    scopeName = scopeName,
                    pageNumber = pageNumber,
                    discoveredCount = deduplicatedVideos.size
                )
            )

            val response = retryPolicy.execute {
                driveApiService.listVideos(
                    pageToken = pageToken,
                    corpora = corpora,
                    driveId = driveId,
                    includeItemsFromAllDrives = includeItemsFromAllDrives,
                    supportsAllDrives = true
                )
            }

            currentCoroutineContext().ensureActive()

            if (response.incompleteSearch) {
                sawIncompleteSearch = true
            }

            val rawFiles: List<DriveFileDto>? = response.files
            for (dto in rawFiles.orEmpty()) {
                val mapped = mapper.toDomain(dto) ?: continue
                if (deduplicatedVideos.containsKey(mapped.id)) {
                    onDuplicateSkipped()
                } else {
                    deduplicatedVideos[mapped.id] = mapped
                }
            }

            val nextToken = response.nextPageToken?.trim()?.takeIf { it.isNotEmpty() } ?: break
            if (nextToken == pageToken || !seenTokens.add(nextToken)) {
                // Guard against infinite pagination loops on repeated page tokens
                break
            }
            pageToken = nextToken
        }

        return sawIncompleteSearch
    }

    private suspend fun fetchAllSharedDrives(): List<SharedDrive> {
        val drives = LinkedHashMap<String, SharedDrive>()
        var pageToken: String? = null
        val seenTokens = mutableSetOf<String>()

        while (true) {
            currentCoroutineContext().ensureActive()

            val response = retryPolicy.execute {
                driveApiService.listSharedDrives(pageToken = pageToken)
            }

            currentCoroutineContext().ensureActive()

            val rawDrives: List<SharedDriveDto>? = response.drives
            for (dto in rawDrives.orEmpty()) {
                val mapped = mapper.toSharedDrive(dto) ?: continue
                drives[mapped.id] = mapped
            }

            val nextToken = response.nextPageToken?.trim()?.takeIf { it.isNotEmpty() } ?: break
            if (nextToken == pageToken || !seenTokens.add(nextToken)) {
                break
            }
            pageToken = nextToken
        }

        return drives.values.toList()
    }

    suspend fun fetchStartPageToken(): NetworkResult<String> {
        val token = tokenProvider.getAccessToken()?.takeIf { it.isNotBlank() }
            ?: return errorResult(
                errorHandler.handleAndClassify(IOException("Google Drive authorization unavailable"))
            )

        return try {
            val response = retryPolicy.execute {
                driveApiService.getStartPageToken()
            }
            val startToken = response.startPageToken?.trim()?.takeIf { it.isNotEmpty() }
            if (startToken != null) {
                NetworkResult.Success(startToken)
            } else {
                NetworkResult.Error(-1, "Google Drive returned empty startPageToken")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiException: DriveApiException) {
            errorResult(apiException.error, apiException.httpStatusCode)
        } catch (throwable: Throwable) {
            errorResult(errorHandler.handleAndClassify(throwable))
        }
    }

    suspend fun scanIncrementalChanges(startPageToken: String): NetworkResult<IncrementalChangesResult> {
        val token = tokenProvider.getAccessToken()?.takeIf { it.isNotBlank() }
            ?: return errorResult(
                errorHandler.handleAndClassify(IOException("Google Drive authorization unavailable"))
            )

        return try {
            var pageToken: String? = startPageToken
            var newestStartPageToken: String? = null
            val seenTokens = mutableSetOf<String>()
            val upsertsById = LinkedHashMap<String, DriveVideo>()
            val removedIds = LinkedHashSet<String>()

            while (pageToken != null) {
                currentCoroutineContext().ensureActive()

                val response = retryPolicy.execute {
                    driveApiService.listChanges(pageToken = pageToken!!)
                }

                currentCoroutineContext().ensureActive()

                val rawChanges: List<DriveChangeDto>? = response.changes
                for (change in rawChanges.orEmpty()) {
                    val fileId = (change.fileId ?: change.file?.id)?.trim()?.takeIf { it.isNotEmpty() }
                    val fileDto = change.file
                    if (change.removed || fileDto == null || fileDto.trashed == true) {
                        if (fileId != null) {
                            upsertsById.remove(fileId)
                            removedIds.add(fileId)
                        }
                    } else {
                        val mapped = mapper.toDomain(fileDto)
                        if (mapped != null) {
                            removedIds.remove(mapped.id)
                            upsertsById[mapped.id] = mapped
                        } else if (fileId != null) {
                            upsertsById.remove(fileId)
                            removedIds.add(fileId)
                        }
                    }
                }

                response.newStartPageToken?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    newestStartPageToken = it
                }

                val nextToken = response.nextPageToken?.trim()?.takeIf { it.isNotEmpty() }
                if (nextToken == null || nextToken == pageToken || !seenTokens.add(nextToken)) {
                    pageToken = null
                } else {
                    pageToken = nextToken
                }
            }

            NetworkResult.Success(
                IncrementalChangesResult(
                    upserts = upsertsById.values.toList(),
                    removedFileIds = removedIds.toList(),
                    newStartPageToken = newestStartPageToken ?: startPageToken
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiException: DriveApiException) {
            errorResult(apiException.error, apiException.httpStatusCode)
        } catch (throwable: Throwable) {
            errorResult(errorHandler.handleAndClassify(throwable))
        }
    }

    private fun errorResult(error: DriveError, httpCode: Int? = null): NetworkResult.Error {
        val code = httpCode ?: when (error) {
            is DriveError.Unauthorized -> 401
            is DriveError.Forbidden, is DriveError.QuotaExceeded -> 403
            is DriveError.RateLimited -> 429
            is DriveError.ServerError -> error.code
            else -> -1
        }
        return NetworkResult.Error(code = code, message = error.message, driveError = error)
    }

    data class IncrementalChangesResult(
        val upserts: List<DriveVideo>,
        val removedFileIds: List<String>,
        val newStartPageToken: String
    )

    companion object {
        const val CORPORA_ALL_DRIVES = "allDrives"
        const val CORPORA_USER = "user"
        const val CORPORA_DRIVE = "drive"
    }
}
