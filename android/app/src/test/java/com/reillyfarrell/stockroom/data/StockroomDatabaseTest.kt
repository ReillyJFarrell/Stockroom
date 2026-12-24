package com.reillyfarrell.stockroom.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockroomDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val schemas = File("schemas/${StockroomDatabase::class.java.name}")

    /** Room checks the result against the current version, so opening it is most of the test. */
    @Test
    fun `every older version upgrades without losing anything`() = runBlocking {
        val versions = schemas.listFiles().orEmpty().map { it.nameWithoutExtension.toInt() }.sorted()
        assertEquals((1..versions.last()).toList(), versions)

        versions.forEach { version ->
            val name = "upgrade-$version.db"
            createOldDatabase(name, version)
            val database = Room.databaseBuilder(context, StockroomDatabase::class.java, name).build()
            try {
                val repository = StockroomRepository(database.dao())
                assertEquals("Version $version", "Pantry", repository.locations.first().single().name)
                assertEquals("Version $version", LocalDate.of(2027, 1, 5), repository.item("i")?.expiresOn)
                assertEquals(0, database.recipeDao().observeAll().first().size)
                assertEquals(0, database.mealDao().observeDay(LocalDate.of(2027, 1, 5)).first().size)
            } finally {
                database.close()
            }
        }
    }

    private fun createOldDatabase(name: String, version: Int) {
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = Json.parseToJsonElement(File(schemas, "$version.json").readText()).jsonObject["database"]!!.jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema["entities"]!!.jsonArray.map { it.jsonObject }.forEach { table ->
                val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(table) + indices).forEach {
                    old.execSQL(it["createSql"].text().replace("\${TABLE_NAME}", table["tableName"].text()))
                }
            }
            schema["setupQueries"]!!.jsonArray.forEach { old.execSQL(it.text()) }
            old.execSQL("INSERT INTO locations (id, name, base_version, dirty, deleted) VALUES ('l', 'Pantry', 1, 0, 0)")
            old.execSQL(
                "INSERT INTO items (id, location_id, name, quantity, expires_on, base_version, dirty, deleted) " +
                    "VALUES ('i', 'l', 'Rice', 1, '2027-01-05', 1, 0, 0)",
            )
            old.version = version
        }
    }

    private fun JsonElement?.text() = this!!.jsonPrimitive.content

    @Test
    fun `dates survive being stored`() {
        val converters = DateConverters()
        val date = LocalDate.of(2027, 1, 5)
        assertEquals("2027-01-05", converters.toText(date))
        assertEquals(date, converters.toDate("2027-01-05"))
        val instant = Instant.ofEpochMilli(1_234)
        assertEquals(instant, converters.toInstant(converters.toMillis(instant)))
        assertNull(converters.toDate(converters.toText(null)))
        assertNull(converters.toInstant(converters.toMillis(null)))
    }
}
