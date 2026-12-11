package com.drivevue.companion

import android.app.Application
import com.drivevue.companion.auth.GoogleAuthManager
import com.drivevue.core.security.keystore.AndroidKeystoreManager
import com.drivevue.core.security.keystore.KeystoreManager
import com.drivevue.core.security.storage.EncryptedTokenStorage
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.CompanionPairingClient

class DriveVueCompanionApp : Application() {

    lateinit var keystoreManager: KeystoreManager
        private set

    lateinit var secureTokenStorage: SecureTokenStorage
        private set

    lateinit var googleAuthManager: GoogleAuthManager
        private set

    lateinit var companionPairingClient: CompanionPairingClient
        private set

    override fun onCreate() {
        super.onCreate()
        keystoreManager = AndroidKeystoreManager()
        secureTokenStorage = EncryptedTokenStorage(this, keystoreManager, "companion_secure_prefs")
        googleAuthManager = GoogleAuthManager()
        companionPairingClient = CompanionPairingClient()
    }
}

