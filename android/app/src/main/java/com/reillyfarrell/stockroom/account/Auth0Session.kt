package com.reillyfarrell.stockroom.account

import android.content.Context
import android.util.Log
import com.auth0.android.Auth0
import com.auth0.android.authentication.AuthenticationAPIClient
import com.auth0.android.authentication.AuthenticationException
import com.auth0.android.authentication.storage.CredentialsManagerException
import com.auth0.android.authentication.storage.SecureCredentialsManager
import com.auth0.android.authentication.storage.SharedPreferencesStorage
import com.auth0.android.provider.WebAuthProvider
import com.reillyfarrell.stockroom.BuildConfig
import com.reillyfarrell.stockroom.data.sync.SignedOutException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Signs in through Auth0's web page with PKCE. The tokens are encrypted with a
 * key that stays in the Android Keystore.
 */
@Singleton
class Auth0Session @Inject constructor(@ApplicationContext context: Context) : Session {
    override val isAvailable =
        listOf(BuildConfig.API_URL, BuildConfig.AUTH0_DOMAIN, BuildConfig.AUTH0_CLIENT_ID).none { it.isEmpty() }

    private val preferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    // Not created without settings, because Auth0 rejects an empty domain.
    private val auth0 by lazy { Auth0.getInstance(context, BuildConfig.AUTH0_CLIENT_ID, BuildConfig.AUTH0_DOMAIN) }
    private val credentials by lazy {
        SecureCredentialsManager(AuthenticationAPIClient(auth0), context, SharedPreferencesStorage(context))
    }

    private val _account = MutableStateFlow(if (isAvailable) savedAccount() else null)
    override val account: StateFlow<Account?> = _account.asStateFlow()

    override suspend fun signIn(context: Context): SignInResult {
        val result = try {
            WebAuthProvider.login(auth0)
                .withScheme("stockroom")
                .withAudience(BuildConfig.AUTH_AUDIENCE)
                // offline_access asks for a refresh token, so people stay signed in.
                .withScope("openid profile email offline_access")
                // Asks who is signing in even if the browser remembers someone, so people can
                // switch accounts.
                .withParameters(mapOf("prompt" to "login"))
                .await(context)
        } catch (e: AuthenticationException) {
            Log.w(TAG, "Sign-in failed", e)
            return when {
                e.isCanceled -> SignInResult.Canceled
                e.isBrowserAppNotAvailable -> SignInResult.NoBrowser
                else -> SignInResult.Failed
            }
        }
        val id = result.user.getId() ?: return SignInResult.Failed
        try {
            credentials.saveCredentials(result)
        } catch (e: CredentialsManagerException) {
            Log.w(TAG, "The tokens couldn't be saved", e)
            return SignInResult.Failed
        }
        preferences.edit().putString(ID, id).putString(EMAIL, result.user.email).apply()
        _account.value = Account(id, result.user.email)
        return SignInResult.SignedIn
    }

    override suspend fun accessToken(): String {
        try {
            return credentials.awaitCredentials().accessToken
        } catch (e: CredentialsManagerException) {
            val cause = e.cause as? AuthenticationException
            val mustSignIn = !credentials.hasValidCredentials() ||
                cause?.isInvalidRefreshToken == true || cause?.isRefreshTokenDeleted == true
            throw if (mustSignIn) SignedOutException() else IOException("Couldn't renew the access token", e)
        }
    }

    override fun signOut() {
        credentials.clearCredentials()
        preferences.edit().clear().apply()
        _account.value = null
    }

    private fun savedAccount(): Account? =
        preferences.getString(ID, null)?.let { Account(it, preferences.getString(EMAIL, null)) }

    private companion object {
        const val TAG = "Auth0Session"
        const val ID = "id"
        const val EMAIL = "email"
    }
}
