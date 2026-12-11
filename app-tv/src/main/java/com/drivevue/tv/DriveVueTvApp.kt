package com.drivevue.tv

import android.app.Application
import com.drivevue.core.security.keystore.AndroidKeystoreManager
import com.drivevue.core.security.keystore.KeystoreManager
import com.drivevue.core.security.storage.EncryptedTokenStorage
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.LocalTokenBrokerServer
import com.drivevue.feature.authentication.broker.TokenRevocationManager

class DriveVueTvApp : Application() {

    lateinit var keystoreManager: KeystoreManager
        private set

    lateinit var secureTokenStorage: SecureTokenStorage
        private set

    lateinit var tokenBrokerServer: LocalTokenBrokerServer
        private set

    lateinit var tokenRevocationManager: TokenRevocationManager
        private set

    override fun onCreate() {
        super.onCreate()
        keystoreManager = AndroidKeystoreManager()
        secureTokenStorage = EncryptedTokenStorage(this, keystoreManager)
        tokenBrokerServer = LocalTokenBrokerServer(secureTokenStorage)
        tokenRevocationManager = TokenRevocationManager(secureTokenStorage)
    }
}

