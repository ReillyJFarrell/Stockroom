package com.reillyfarrell.stockroom.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/** What the API needs to know about a row that was changed on this phone. */
data class SyncState(
    /** The version last received from the API, or 0 if it has never seen the row. */
    @ColumnInfo(name = "base_version") val baseVersion: Long = 0,
    /** Changed on this phone and not sent yet. */
    val dirty: Boolean = true,
    /** Deleted rows stay until the API has been told. */
    val deleted: Boolean = false,
)

@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey val id: String,
    val name: String,
    @Embedded val sync: SyncState = SyncState(),
)

@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
        ),
    ],
    indices = [Index("location_id")],
)
data class ItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "location_id") val locationId: String,
    val name: String,
    val barcode: String?,
    val quantity: Int,
    /** Running low at or below this quantity. Null turns the warning off. */
    @ColumnInfo(name = "low_stock_threshold") val lowStockThreshold: Int?,
    @ColumnInfo(name = "expires_on") val expiresOn: LocalDate?,
    @Embedded val sync: SyncState = SyncState(),
)

/** An item with the name of the place it's kept, as the lists show it. */
data class ItemWithLocation(
    @Embedded val item: ItemEntity,
    @ColumnInfo(name = "location_name") val locationName: String,
)

data class LocationWithCount(
    val id: String,
    val name: String,
    @ColumnInfo(name = "item_count") val itemCount: Int,
)
