package com.reillyfarrell.stockroom.data.recipe

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

interface RecipeRepository {
    /** In order of name. */
    val recipes: Flow<List<Recipe>>

    /** Emits null if there's no such recipe. */
    fun recipe(id: String): Flow<Recipe?>

    suspend fun add(drafts: List<RecipeDraft>)

    suspend fun update(recipe: Recipe)

    suspend fun delete(id: String)
}

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes ORDER BY name COLLATE NOCASE, id")
    fun observeAll(): Flow<List<Recipe>>

    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observe(id: String): Flow<Recipe?>

    @Upsert
    suspend fun save(recipes: List<Recipe>)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun delete(id: String)
}

/** Keeps recipes in the phone's own database. */
class RoomRecipeRepository @Inject constructor(private val dao: RecipeDao) : RecipeRepository {
    override val recipes: Flow<List<Recipe>> = dao.observeAll()

    override fun recipe(id: String): Flow<Recipe?> = dao.observe(id)

    override suspend fun add(drafts: List<RecipeDraft>) = dao.save(
        drafts.map {
            Recipe(UUID.randomUUID().toString(), it.name, it.ingredients.joinToString("\n"), it.directions)
        },
    )

    override suspend fun update(recipe: Recipe) = dao.save(listOf(recipe))

    override suspend fun delete(id: String) = dao.delete(id)
}
