package com.drivevue.feature.library.testutil

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.storage.SecureTokenStorage

class FakeSecureTokenStorage(
    initialTokens: AuthTokenBundle? = null,
    initialUser: UserAccount? = null
) : SecureTokenStorage {
    var storedTokens: AuthTokenBundle? = initialTokens
    var storedUser: UserAccount? = initialUser
    var clearAllCount: Int = 0
        private set

    override suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount) {
        storedTokens = tokens
        storedUser = user
    }

    override suspend fun getTokens(): AuthTokenBundle? = storedTokens

    override suspend fun getUser(): UserAccount? = storedUser

    override suspend fun clearAll() {
        storedTokens = null
        storedUser = null
        clearAllCount++
    }

    override fun hasValidTokens(): Boolean = storedTokens != null
}
