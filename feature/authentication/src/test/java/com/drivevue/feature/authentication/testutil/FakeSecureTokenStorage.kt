package com.drivevue.feature.authentication.testutil

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.storage.SecureTokenStorage

class FakeSecureTokenStorage : SecureTokenStorage {
    var storedTokens: AuthTokenBundle? = null
    var storedUser: UserAccount? = null

    override suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount) {
        storedTokens = tokens
        storedUser = user
    }

    override suspend fun getTokens(): AuthTokenBundle? = storedTokens

    override suspend fun getUser(): UserAccount? = storedUser

    override suspend fun clearAll() {
        storedTokens = null
        storedUser = null
    }

    override fun hasValidTokens(): Boolean = storedTokens != null
}

