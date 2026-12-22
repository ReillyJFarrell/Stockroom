package com.reillyfarrell.stockroom.account

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/** Who is signed in, and how to act for them. */
interface Session {
    /** False in builds with no Auth0 or API settings. Sign-in is hidden then. */
    val isAvailable: Boolean

    /** Null while signed out. */
    val account: StateFlow<Account?>

    /** [context] must be an activity, because this opens the browser. */
    suspend fun signIn(context: Context): SignInResult

    /**
     * Gets a new token first if the last one is about to expire.
     *
     * Throws [java.io.IOException] when trying again later could help, and
     * [com.reillyfarrell.stockroom.data.sync.SignedOutException] when the person
     * has to sign in again.
     */
    suspend fun accessToken(): String

    /** Forgets the tokens on this phone. */
    fun signOut()
}

data class Account(val id: String, val email: String?)

enum class SignInResult { SignedIn, Canceled, NoBrowser, Failed }
