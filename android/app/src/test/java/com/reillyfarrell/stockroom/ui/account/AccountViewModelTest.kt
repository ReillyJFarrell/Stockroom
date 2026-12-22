package com.reillyfarrell.stockroom.ui.account

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.account.Account
import com.reillyfarrell.stockroom.account.Session
import com.reillyfarrell.stockroom.account.SignInResult
import com.reillyfarrell.stockroom.account.SyncScheduler
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.sync.SyncApi
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AccountViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, StockroomDatabase::class.java).build()
    private val repository = StockroomRepository(database.dao())
    private val server = MockWebServer()
    private val session = FakeSession()
    private lateinit var viewModel: AccountViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server.start()
        val engine = SyncEngine(database, SyncApi(OkHttpClient(), server.url("/")), Clock.systemUTC())
        viewModel = AccountViewModel(session, engine, SyncScheduler(context, session, engine))
    }

    @After
    fun tearDown() {
        server.close()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `a failed sign-in says so, and trying again clears it`() = runBlocking {
        session.nextResult = SignInResult.Failed
        viewModel.signIn(context)
        await { it.signInProblem == SignInResult.Failed }

        session.nextResult = SignInResult.Canceled
        viewModel.signIn(context)
        assertEquals(null, await { it.signInProblem == null && !it.isBusy }.account)
    }

    @Test
    fun `signing out with nothing unsent removes everything from the phone`() = runBlocking {
        session.account.value = Account("me", "me@example.com")
        viewModel.signOut()

        await { it.account == null && !it.isBusy }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `signing out offline asks before losing changes`() = runBlocking {
        session.account.value = Account("me", "me@example.com")
        repository.addLocation("Pantry")
        server.close()

        viewModel.signOut()
        val asking = await { it.confirmSignOut && !it.isBusy }
        assertEquals(1, asking.unsentCount)
        assertNotNull(asking.account)

        viewModel.staySignedIn()
        await { !it.confirmSignOut }
        assertEquals(1, repository.locations.first().size)

        viewModel.signOut()
        await { it.confirmSignOut && !it.isBusy }
        viewModel.signOutAnyway()
        await { it.account == null && !it.isBusy }
        assertEquals(0, repository.locations.first().size)
    }

    @Test
    fun `a server error while signing out keeps the changes too`() = runBlocking {
        session.account.value = Account("me", null)
        repository.addLocation("Pantry")
        server.enqueue(MockResponse(code = 400))

        viewModel.signOut()

        await { it.confirmSignOut && !it.isBusy }
        assertEquals(1, repository.locations.first().size)
    }

    private suspend fun await(condition: (AccountState) -> Boolean): AccountState =
        withTimeout(5_000) { viewModel.state.filterNotNull().first(condition) }

    private class FakeSession : Session {
        var nextResult = SignInResult.Canceled
        override val isAvailable = true
        override val account = MutableStateFlow<Account?>(null)
        override suspend fun signIn(context: Context) = nextResult
        override suspend fun accessToken() = "token"
        override fun signOut() {
            account.value = null
        }
    }
}
