package com.reillyfarrell.stockroom.data

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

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
    fun clock(): Clock = Clock.systemDefaultZone()
}
