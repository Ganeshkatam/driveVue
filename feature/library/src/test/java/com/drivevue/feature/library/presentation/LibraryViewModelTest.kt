package com.drivevue.feature.library.presentation

import com.google.gson.GsonBuilder
import com.drivevue.core.common.model.DriveError
import com.drivevue.core.network.drive.DriveApiService
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.feature.library.data.mapper.DriveFileMapper
import com.drivevue.feature.library.data.repository.DriveRepositoryImpl
import com.drivevue.feature.library.data.scanner.DriveScanner
import com.drivevue.feature.library.domain.usecase.ScanDriveLibraryUseCase
import com.drivevue.feature.library.testutil.FakeDriveFileDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        server = MockWebServer()
        server.start()

        val apiService = Retrofit.Builder()
            .baseUrl(server.url("/drive/v3/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()
            .create(DriveApiService::class.java)

        val errorHandler = DriveErrorHandler()
        val retryPolicy = RetryPolicy(maxRetries = 1, delayFn = {}, errorHandler = errorHandler)
        val scanner = DriveScanner(apiService, { "token" }, errorHandler, retryPolicy, DriveFileMapper())
        val repo = DriveRepositoryImpl(scanner, FakeDriveFileDao())
        viewModel = LibraryViewModel(repo, ScanDriveLibraryUseCase(repo))
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun `startScan populates videos in uiState on completion`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"vm_1","name":"BladeRunner.mkv","mimeType":"video/x-matroska","size":"999"}]}"""
            )
        )

        viewModel.startScan()
        val state = withTimeout(5000) {
            viewModel.uiState.first { !it.isScanning && it.videos.isNotEmpty() }
        }

        assertFalse(state.isScanning)
        assertNull(state.error)
        assertEquals(1, state.videos.size)
        assertEquals("BladeRunner.mkv", state.videos.single().name)
    }

    @Test
    fun `startScan sets requiresReauth when 401 occurs`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("""{"error":{"code":401,"message":"Expired"}}""")
        )

        viewModel.startScan()
        val state = withTimeout(5000) {
            viewModel.uiState.first { !it.isScanning && it.error != null }
        }

        assertFalse(state.isScanning)
        assertTrue(state.requiresReauth)
        assertTrue(state.error is DriveError.Unauthorized)
    }
}
