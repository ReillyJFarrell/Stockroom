package com.reillyfarrell.stockroom

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.reillyfarrell.stockroom.account.Account
import com.reillyfarrell.stockroom.account.Session
import com.reillyfarrell.stockroom.account.SignInResult
import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.StockroomDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.rules.ExternalResource

val TODAY: LocalDate = LocalDate.of(2026, 12, 22)
val TEST_CLOCK: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

/** An empty database, and a main thread for view models. */
@OptIn(ExperimentalCoroutinesApi::class)
class StockroomRule : ExternalResource() {
    lateinit var database: StockroomDatabase
        private set

    override fun before() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StockroomDatabase::class.java,
        ).build()
    }

    override fun after() {
        // The database is left open, because a view model can still be reading from it. Closing it
        // then makes a later test fail. It's only in memory, so it goes away by itself.
        Dispatchers.resetMain()
    }
}

/** Waits for a value that isn't null and meets [condition]. */
suspend fun <T : Any> Flow<T?>.await(condition: (T) -> Boolean = { true }): T =
    withTimeout(5_000) { filterNotNull().first(condition) }

fun itemRow(name: String, expiresOn: LocalDate? = null, quantity: Int = 1, location: String = "Pantry") =
    ItemWithLocation(ItemEntity(name, location, name, null, quantity, null, expiresOn), location)

class FakeSession(signedIn: Boolean = false) : Session {
    /** Thrown in place of handing out a token. */
    var tokenProblem: Exception? = null
    override val isAvailable = true
    override val account = MutableStateFlow(if (signedIn) Account("me", "me@example.com") else null)
    override suspend fun signIn(context: Context) = SignInResult.Canceled
    override suspend fun accessToken(): String = tokenProblem?.let { throw it } ?: "token"
    override fun signOut() {
        account.value = null
    }
}
