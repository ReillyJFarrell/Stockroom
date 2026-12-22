package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.data.StockroomDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface RecipeModule {
    @Binds
    fun repository(repository: RoomRecipeRepository): RecipeRepository

    @Binds
    fun importer(importer: DocumentRecipeImporter): RecipeImporter

    @Binds
    fun parser(parser: PrintedRecipeParser): RecipeParser

    @Binds
    fun reader(reader: PdfDocumentReader): DocumentReader

    companion object {
        @Provides
        fun dao(database: StockroomDatabase): RecipeDao = database.recipeDao()
    }
}
