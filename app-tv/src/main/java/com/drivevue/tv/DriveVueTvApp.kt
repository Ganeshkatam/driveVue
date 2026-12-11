package com.drivevue.tv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.drivevue.core.database.DriveVueDatabase
import com.drivevue.core.metadata.image.TmdbImageLoaderFactory
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.metadata.repository.MetadataRepositoryImpl
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveApiService
import com.drivevue.core.network.drive.DriveNetworkModule
import com.drivevue.core.network.tmdb.TmdbApiKeyProvider
import com.drivevue.core.network.tmdb.TmdbApiService
import com.drivevue.core.network.tmdb.TmdbNetworkModule
import com.drivevue.core.network.util.ConnectivityNetworkMonitor
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.core.security.keystore.AndroidKeystoreManager
import com.drivevue.core.security.keystore.KeystoreManager
import com.drivevue.core.security.storage.EncryptedTokenStorage
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.LocalTokenBrokerServer
import com.drivevue.feature.authentication.broker.TokenRevocationManager
import com.drivevue.feature.library.data.auth.SecureDriveAuthBridge
import com.drivevue.feature.library.data.repository.DriveRepositoryImpl
import com.drivevue.feature.library.data.scanner.DriveScanner
import com.drivevue.feature.library.domain.repository.DriveRepository
import com.drivevue.tv.sync.LibrarySyncDependenciesProvider

class DriveVueTvApp : Application(), SingletonImageLoader.Factory, LibrarySyncDependenciesProvider {

    lateinit var keystoreManager: KeystoreManager
        private set

    override lateinit var secureTokenStorage: SecureTokenStorage
        private set

    lateinit var tokenBrokerServer: LocalTokenBrokerServer
        private set

    lateinit var tokenRevocationManager: TokenRevocationManager
        private set

    override lateinit var database: DriveVueDatabase
        private set

    override lateinit var driveRepository: DriveRepository
        private set

    lateinit var driveTokenProvider: DriveAccessTokenProvider
        private set

    override lateinit var metadataRepository: MetadataRepository
        private set

    override lateinit var networkMonitor: NetworkMonitor
        private set

    val isTmdbConfigured: Boolean
        get() = BuildConfig.TMDB_API_TOKEN.isNotBlank()

    override fun onCreate() {
        super.onCreate()
        networkMonitor = ConnectivityNetworkMonitor(this)
        keystoreManager = AndroidKeystoreManager()
        secureTokenStorage = EncryptedTokenStorage(this, keystoreManager)
        tokenBrokerServer = LocalTokenBrokerServer(secureTokenStorage)
        tokenRevocationManager = TokenRevocationManager(secureTokenStorage)

        database = DriveVueDatabase.getInstance(this)

        val authBridge = SecureDriveAuthBridge(secureTokenStorage)
        driveTokenProvider = authBridge
        val driveApiService: DriveApiService = DriveNetworkModule.createDriveApiService(authBridge)
        val scanner = DriveScanner(
            driveApiService = driveApiService,
            tokenProvider = authBridge
        )
        driveRepository = DriveRepositoryImpl(
            driveScanner = scanner,
            driveFileDao = database.driveFileDao()
        )

        val tmdbKeyProvider = TmdbApiKeyProvider {
            BuildConfig.TMDB_API_TOKEN.takeIf { it.isNotBlank() }
        }
        val tmdbApiService: TmdbApiService = TmdbNetworkModule.createTmdbApiService(tmdbKeyProvider)
        metadataRepository = MetadataRepositoryImpl(
            tmdbApiService = tmdbApiService,
            movieDao = database.movieDao(),
            driveFileDao = database.driveFileDao()
        )
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return TmdbImageLoaderFactory.create(context)
    }
}
