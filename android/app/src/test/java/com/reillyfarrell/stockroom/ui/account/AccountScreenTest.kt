package com.reillyfarrell.stockroom.ui.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.account.Account
import com.reillyfarrell.stockroom.account.SignInResult
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val signedOut = AccountState(null, null, 0, false)
    private val signedIn = AccountState(Account("me", "me@example.com"), null, 0, false)
    private var state by mutableStateOf(signedOut)
    private val taps = mutableListOf<String>()

    private fun show(first: AccountState) {
        state = first
        compose.setContent {
            AccountContent(
                state, {}, { taps += "in" }, { taps += "sync" }, { taps += "out" }, { taps += "anyway" }, { taps += "stay" },
            )
        }
    }

    private fun see(text: String) = compose.onNodeWithText(text).assertExists()

    @Test
    fun `signing in, and what can go wrong`() {
        show(signedOut)
        compose.onNodeWithText("Sign in").performClick()
        assertEquals(listOf("in"), taps)
        state = signedOut.copy(signInProblem = SignInResult.NoBrowser)
        see("Signing in needs a web browser, and this phone doesn't have one.")
        state = signedOut.copy(signInProblem = SignInResult.Failed)
        see("Sign-in didn't work. Check your connection and try again.")
        state = signedOut.copy(isBusy = true)
        compose.onNodeWithText("Sign in").assertIsNotEnabled()
    }

    @Test
    fun `says how far syncing is`() {
        show(signedIn)
        see("me@example.com")
        see("Not synced yet")
        state = signedIn.copy(isSyncing = true)
        see("Syncing…")
        compose.onNodeWithText("Sync now").assertIsNotEnabled()
        state = signedIn.copy(unsentCount = 2, syncedAt = Instant.EPOCH)
        see("2 changes waiting to be backed up")
        state = signedIn.copy(account = Account("me", null), syncedAt = Instant.EPOCH)
        see("Everything is backed up")
        see("Your account")
        compose.onNodeWithText("Sync now").performClick()
        compose.onNodeWithText("Sign out").performClick()
        assertEquals(listOf("sync", "out"), taps)
    }

    @Test
    fun `asks before losing changes`() {
        show(signedIn.copy(unsentCount = 1, confirmSignOut = true))
        see("1 change couldn't be sent. Signing out now deletes it for good.")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Sign out anyway").performClick()
        assertEquals(listOf("stay", "anyway"), taps)
    }
}
