package com.reillyfarrell.stockroom.ui.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.account.Account
import com.reillyfarrell.stockroom.account.Session
import com.reillyfarrell.stockroom.account.SignInResult
import com.reillyfarrell.stockroom.account.SyncScheduler
import com.reillyfarrell.stockroom.data.sync.SignedOutException
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

private const val LAST_SYNC_MILLIS = 15_000L

data class AccountState(
    val account: Account?,
    val syncedAt: Instant?,
    val unsentCount: Int,
    val isSyncing: Boolean,
    /** Signing in or out right now. */
    val isBusy: Boolean = false,
    val signInProblem: SignInResult? = null,
    /** Signing out would lose changes, so the person has to agree first. */
    val confirmSignOut: Boolean = false,
)

private data class Progress(
    val isBusy: Boolean = false,
    val signInProblem: SignInResult? = null,
    val confirmSignOut: Boolean = false,
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val session: Session,
    private val engine: SyncEngine,
    private val scheduler: SyncScheduler,
) : ViewModel() {
    private val progress = MutableStateFlow(Progress())

    /** Null until the first read finishes. */
    val state: StateFlow<AccountState?> = combine(
        session.account,
        engine.progress,
        engine.unsentCount,
        scheduler.isSyncing,
        progress,
    ) { account, synced, unsent, isSyncing, progress ->
        AccountState(
            account = account,
            syncedAt = synced?.syncedAt,
            unsentCount = unsent,
            isSyncing = isSyncing,
            isBusy = progress.isBusy,
            signInProblem = progress.signInProblem,
            confirmSignOut = progress.confirmSignOut,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun signIn(activity: Context) = whileBusy {
        val result = session.signIn(activity)
        if (result == SignInResult.SignedIn) scheduler.syncNow()
        val isProblem = result == SignInResult.Failed || result == SignInResult.NoBrowser
        progress.update { it.copy(signInProblem = result.takeIf { isProblem }) }
    }

    fun syncNow() = scheduler.syncNow()

    /** Sends the last changes first, and asks before losing any that can't be sent. */
    fun signOut() = whileBusy {
        val account = session.account.value ?: return@whileBusy
        if (engine.unsentCount.first() > 0) {
            withTimeoutOrNull(LAST_SYNC_MILLIS) {
                try {
                    engine.sync(account.id, session::accessToken)
                } catch (_: IOException) {
                } catch (_: SignedOutException) {
                } catch (_: IllegalStateException) {
                    // Whatever went wrong, the count below says if anything would be lost.
                }
            }
        }
        if (engine.unsentCount.first() > 0) {
            progress.update { it.copy(confirmSignOut = true) }
        } else {
            removeAccount()
        }
    }

    fun signOutAnyway() = whileBusy {
        progress.update { it.copy(confirmSignOut = false) }
        removeAccount()
    }

    fun staySignedIn() = progress.update { it.copy(confirmSignOut = false) }

    private suspend fun removeAccount() {
        // In this order, so that a sync that is about to start finds no account.
        session.signOut()
        scheduler.cancel()
        engine.clear()
    }

    private fun whileBusy(action: suspend () -> Unit) {
        if (progress.value.isBusy) return
        progress.update { it.copy(isBusy = true, signInProblem = null) }
        viewModelScope.launch {
            try {
                action()
            } finally {
                progress.update { it.copy(isBusy = false) }
            }
        }
    }
}
