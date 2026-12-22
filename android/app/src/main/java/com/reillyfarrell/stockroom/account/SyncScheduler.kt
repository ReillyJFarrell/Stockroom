package com.reillyfarrell.stockroom.account

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

private const val WORK_NAME = "sync"

/** Waits for a pause, so tapping + five times makes one sync. */
private const val QUIET_MILLIS = 3_000L

/** Syncs when the app opens and after changes, once there's a connection. */
@Singleton
class SyncScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val session: Session,
    private val engine: SyncEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val workManager get() = WorkManager.getInstance(context)

    val isSyncing: Flow<Boolean>
        get() = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME)
            .map { work -> work.any { it.state == WorkInfo.State.RUNNING } }

    @OptIn(FlowPreview::class)
    fun start() {
        if (!session.isAvailable) return
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = syncSoon()
            },
        )
        scope.launch {
            combine(session.account, engine.unsentCount) { account, unsent -> account to unsent }
                .debounce(QUIET_MILLIS)
                .collect { (_, unsent) -> if (unsent > 0) syncSoon() }
        }
    }

    fun syncSoon() = enqueue(ExistingWorkPolicy.KEEP)

    /** Skips the wait after a failed try. */
    fun syncNow() = enqueue(ExistingWorkPolicy.REPLACE)

    private fun enqueue(policy: ExistingWorkPolicy) {
        if (session.account.value == null) return
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofSeconds(30))
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, policy, request)
    }

    fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }
}
