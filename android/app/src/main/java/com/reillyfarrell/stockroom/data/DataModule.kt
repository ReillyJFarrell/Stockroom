package com.reillyfarrell.stockroom.data

import android.content.Context
import androidx.room.Room
import com.reillyfarrell.stockroom.data.meal.MealDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Duration
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): StockroomDatabase =
        Room.databaseBuilder(context, StockroomDatabase::class.java, "stockroom.db").build()

    @Provides
    fun dao(database: StockroomDatabase): StockroomDao = database.dao()

    @Provides
    fun mealDao(database: StockroomDatabase): MealDao = database.mealDao()

    @Provides
    @Singleton
    fun httpClient(): OkHttpClient =
        OkHttpClient.Builder().callTimeout(Duration.ofSeconds(8)).build()

    @Provides
    fun clock(): Clock = Clock.systemDefaultZone()
}
