package com.reillyfarrell.stockroom.account

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reillyfarrell.stockroom.data.sync.SignedOutException
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException

private const val MAX_ATTEMPTS = 5

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val session: Session,
    private val engine: SyncEngine,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val account = session.account.value ?: return Result.success()
        return try {
            engine.sync(account.id, session::accessToken)
            Result.success()
        } catch (e: IOException) {
            // The next change or app start tries again anyway.
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        } catch (e: SignedOutException) {
            // Keeps what's on the phone. It syncs once the person signs in again.
            session.signOut()
            Result.failure()
        } catch (e: IllegalStateException) {
            Log.e("SyncWorker", "Sync failed in a way that trying again won't fix", e)
            Result.failure()
        }
    }
}
