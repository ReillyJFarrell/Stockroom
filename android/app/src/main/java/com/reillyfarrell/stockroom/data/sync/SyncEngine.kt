package com.reillyfarrell.stockroom.data.sync

import androidx.room.withTransaction
import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.data.LocationEntity
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate

private const val MAX_FOLLOW_UPS = 3

/**
 * Sends this phone's changes to the API and stores what comes back.
 *
 * The person can keep editing while a sync is running, so a row is only
 * replaced with the API's copy if it's still the same as when it was sent.
 */
class SyncEngine(
    private val database: StockroomDatabase,
    private val api: SyncApi,
    private val clock: Clock,
) {
    private val dao = database.syncDao()
    private val mutex = Mutex()

    val progress: Flow<SyncProgress?> = dao.observeProgress()
    val unsentCount: Flow<Int> = dao.observeUnsentCount()

    /**
     * Anything added before the first sign-in joins that account. [getToken] runs
     * once no other sync or [clear] is, so it can stop a sync after a sign-out.
     */
    suspend fun sync(accountId: String, getToken: suspend () -> String) = mutex.withLock {
        val accessToken = getToken()
        val owner = dao.progress()?.accountId
        // Never mix two people's things, even if the last one didn't sign out properly.
        if (owner != null && owner != accountId) removeEverything()

        var followUps = 0
        do {
            // Locations go first, because the API refuses items in places it doesn't know.
            val locations = dao.unsentLocations(MAX_ROWS_PER_SYNC)
            val items = if (locations.size < MAX_ROWS_PER_SYNC) dao.unsentItems(MAX_ROWS_PER_SYNC) else emptyList()
            val response = api.sync(
                accessToken,
                SyncRequest(dao.progress()?.cursor ?: 0, locations.map { it.toPushed() }, items.map { it.toPushed() }),
            )
            database.withTransaction {
                apply(response, locations, items)
                dao.saveProgress(
                    SyncProgress(accountId = accountId, cursor = response.cursor, syncedAt = clock.instant()),
                )
            }
            val fullBatch = locations.size == MAX_ROWS_PER_SYNC || items.size == MAX_ROWS_PER_SYNC
            // Something is also left over if it was edited during the sync, or if a
            // conflict needs a second try. The limit is there in case that never ends.
        } while (fullBatch || (dao.observeUnsentCount().first() > 0 && followUps++ < MAX_FOLLOW_UPS))
    }

    /** Forgets everything on this phone, so the next person to sign in starts clean. */
    suspend fun clear() = mutex.withLock { removeEverything() }

    private suspend fun removeEverything() = database.withTransaction {
        dao.clearItems()
        dao.clearLocations()
        dao.clearMyFoods()
        dao.clearRecipes()
        dao.clearMeals()
        dao.clearProgress()
    }

    private suspend fun apply(
        response: SyncResponse,
        sentLocations: List<LocationEntity>,
        sentItems: List<ItemEntity>,
    ) {
        val conflicts = response.conflicts.mapTo(mutableSetOf()) { it.id }
        val sentLocationsById = sentLocations.associateBy { it.id }
        val sentItemsById = sentItems.associateBy { it.id }

        response.locations.forEach { server ->
            val local = dao.location(server.id)
            val sent = sentLocationsById[server.id]
            when {
                local == null || !local.sync.dirty || local == sent ->
                    if (local != null || !server.deleted) dao.saveLocation(server.toEntity())
                // Edited since it was sent. The edit builds on the version just saved.
                sent != null && server.id !in conflicts ->
                    dao.saveLocation(local.copy(sync = local.sync.copy(baseVersion = server.version)))
                // Otherwise the next sync sends the edit and settles the conflict.
            }
        }

        response.items.forEach { server ->
            val local = dao.item(server.id)
            val sent = sentItemsById[server.id]
            when {
                local == null || !local.sync.dirty || local == sent ->
                    if (server.deleted) dao.removeItem(server.id) else dao.saveItem(server.toEntity())
                sent != null && server.id !in conflicts ->
                    dao.saveItem(local.copy(sync = local.sync.copy(baseVersion = server.version)))
            }
        }

        // Rows made and deleted before the API ever saw them don't come back.
        val returned = (response.locations.map { it.id } + response.items.map { it.id }).toSet()
        sentItems.filter { it.sync.deleted && it.id !in returned && it.id !in conflicts }
            .forEach { if (dao.item(it.id) == it) dao.removeItem(it.id) }
        sentLocations.filter { it.sync.deleted && it.id !in returned && it.id !in conflicts }
            .forEach {
                if (dao.location(it.id) == it) dao.saveLocation(it.copy(sync = it.sync.copy(dirty = false)))
            }

        restoreLocationsStillInUse(response)
        dao.removeDeletedLocations()
    }

    /**
     * Another device can delete a location while this one, offline, puts
     * something in it. Bringing the location back keeps the new item.
     */
    private suspend fun restoreLocationsStillInUse(response: SyncResponse) {
        val deleted = response.locations.filter { it.deleted }.map { it.id }
        val missing = response.conflicts.filter { it.reason == "location_not_found" }
            .mapNotNull { dao.item(it.id)?.locationId }
        (deleted + missing).distinct().forEach { id ->
            val location = dao.location(id) ?: return@forEach
            if (location.sync.deleted && dao.countItems(id) > 0) {
                dao.saveLocation(location.copy(sync = location.sync.copy(dirty = true, deleted = false)))
            }
        }
    }
}

private fun LocationEntity.toPushed() = PushedLocation(id, sync.baseVersion, sync.deleted, name)

private fun ItemEntity.toPushed() = PushedItem(
    id = id,
    baseVersion = sync.baseVersion,
    deleted = sync.deleted,
    locationId = locationId,
    name = name,
    barcode = barcode,
    quantity = quantity,
    lowStockThreshold = lowStockThreshold,
    expiresOn = expiresOn?.toString(),
)

private fun ServerLocation.toEntity() =
    LocationEntity(id, name, SyncState(baseVersion = version, dirty = false, deleted = deleted))

private fun ServerItem.toEntity() = ItemEntity(
    id = id,
    locationId = locationId,
    name = name,
    barcode = barcode,
    quantity = quantity,
    lowStockThreshold = lowStockThreshold,
    expiresOn = expiresOn?.let(LocalDate::parse),
    sync = SyncState(baseVersion = version, dirty = false),
)
