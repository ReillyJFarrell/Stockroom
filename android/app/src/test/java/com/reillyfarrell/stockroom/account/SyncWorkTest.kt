package com.reillyfarrell.stockroom.account

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.reillyfarrell.stockroom.FakeSession
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.data.sync.SignedOutException
import com.reillyfarrell.stockroom.data.sync.SyncApi
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkTest {
    @get:Rule
    val rule = StockroomRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val session = FakeSession(signedIn = true)
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        server.start()
        engine = SyncEngine(rule.database, SyncApi(OkHttpClient(), server.url("/")), TEST_CLOCK)
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
    }

    @After
    fun tearDown() = server.close()

    private fun work(attempt: Int = 0): Result = runBlocking {
        TestListenableWorkerBuilder<SyncWorker>(context, runAttemptCount = attempt)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = SyncWorker(appContext, workerParameters, session, engine)
                },
            )
            .build()
            .doWork()
    }

    private fun scheduled() =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork("sync").get().map { it.state }

    @Test
    fun `a sync that works is done`() {
        server.enqueue(MockResponse(body = """{"cursor":1,"locations":[],"items":[],"conflicts":[]}"""))
        assertEquals(Result.success(), work())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `there's nothing to do while signed out`() {
        session.signOut()
        assertEquals(Result.success(), work())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `connection trouble is retried, but not forever`() {
        session.tokenProblem = IOException("Offline")
        assertEquals(Result.retry(), work())
        assertEquals(Result.failure(), work(attempt = 5))
    }

    @Test
    fun `a rejected token signs the person out`() {
        session.tokenProblem = SignedOutException()
        assertEquals(Result.failure(), work())
        assertNull(session.account.value)
    }

    @Test
    fun `a request the API refuses isn't retried`() {
        server.enqueue(MockResponse(code = 400))
        assertEquals(Result.failure(), work())
    }

    @Test
    fun `syncs are only scheduled while signed in, one at a time, and can be canceled`() {
        val scheduler = SyncScheduler(context, session, engine)
        repeat(3) { scheduler.syncSoon() }
        assertEquals(listOf(WorkInfo.State.ENQUEUED), scheduled())
        scheduler.cancel()
        assertEquals(listOf(WorkInfo.State.CANCELLED), scheduled())

        session.signOut()
        scheduler.syncNow()
        assertEquals(listOf(WorkInfo.State.CANCELLED), scheduled())
    }
}
