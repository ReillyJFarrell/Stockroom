package com.reillyfarrell.stockroom.data.measure

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.reillyfarrell.stockroom.data.ItemEntity

/**
 * How full an item is, for things that are used a little at a time. Kept on
 * this phone only. The rest of an item's quantity is taken to be full.
 */
@Entity(
    tableName = "measures",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class Measure(
    @PrimaryKey @ColumnInfo(name = "item_id") val itemId: String,
    /** How much a full one holds. */
    val size: Double,
    val unit: MeasureUnit,
    /** What's left in the open one, in the same unit. */
    val left: Double = size,
) {
    /** What's left of all of them together. */
    fun total(quantity: Int): Amount = Amount(if (quantity <= 0) 0.0 else (quantity - 1) * size + left, unit)

    /** Shares [total] out again: how many there are now, and how full the open one is. */
    fun withTotal(total: Double): Pair<Int, Measure> {
        // Converting between units leaves crumbs, which shouldn't count as something left.
        val crumbs = size * 0.001
        if (total <= crumbs) return 0 to copy(left = size)
        val full = ((total - crumbs) / size).toInt()
        return full + 1 to copy(left = (total - full * size).coerceAtMost(size))
    }
}

/** Something used while cooking: an [amount] of it, or a [count] of whole ones. */
data class Use(val itemId: String, val amount: Amount? = null, val count: Int = 0)
