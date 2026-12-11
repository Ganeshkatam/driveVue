package com.drivevue.companion

import android.app.Application
import com.drivevue.companion.auth.GoogleAuthManager
import com.drivevue.companion.auth.PendingAuthStore
import com.drivevue.companion.auth.SharedPrefsPendingAuthStore
import com.drivevue.core.security.keystore.AndroidKeystoreManager
import com.drivevue.core.security.keystore.KeystoreManager
import com.drivevue.core.security.storage.EncryptedTokenStorage
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.CompanionPairingClient
import com.drivevue.feature.authentication.broker.TokenRevocationManager

class DriveVueCompanionApp : Application() {

    lateinit var keystoreManager: KeystoreManager
        private set

    lateinit var secureTokenStorage: SecureTokenStorage
        private set

    lateinit var pendingAuthStore: PendingAuthStore
        private set

    lateinit var googleAuthManager: GoogleAuthManager
        private set

    lateinit var companionPairingClient: CompanionPairingClient
        private set

    lateinit var tokenRevocationManager: TokenRevocationManager
        private set

    override fun onCreate() {
        super.onCreate()
        keystoreManager = AndroidKeystoreManager()
        secureTokenStorage = EncryptedTokenStorage(this, keystoreManager, "companion_secure_prefs")
        pendingAuthStore = SharedPrefsPendingAuthStore(this)
        googleAuthManager = GoogleAuthManager()
        companionPairingClient = CompanionPairingClient()
        tokenRevocationManager = TokenRevocationManager(secureTokenStorage)
    }
}
