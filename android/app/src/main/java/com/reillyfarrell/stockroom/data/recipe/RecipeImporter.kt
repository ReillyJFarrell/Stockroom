package com.reillyfarrell.stockroom.data.recipe

import android.net.Uri
import java.io.IOException
import javax.inject.Inject

/** Turns a file into recipes. A new source, such as photos or web pages, only needs another one of these. */
fun interface RecipeImporter {
    /** Empty if the file has no recipes. Throws an [IOException] if it can't be opened. */
    suspend fun recipesIn(uri: Uri): List<RecipeDraft>
}

class DocumentRecipeImporter @Inject constructor(
    private val reader: DocumentReader,
    private val parser: RecipeParser,
) : RecipeImporter {
    override suspend fun recipesIn(uri: Uri): List<RecipeDraft> = parser.parse(reader.read(uri))
}
