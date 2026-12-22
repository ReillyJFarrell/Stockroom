package com.reillyfarrell.stockroom.account

import com.reillyfarrell.stockroom.BuildConfig
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.sync.SyncApi
import com.reillyfarrell.stockroom.data.sync.SyncEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Clock
import java.time.Duration
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AccountModule {
    @Binds
    abstract fun session(session: Auth0Session): Session

    companion object {
        @Provides
        @Singleton
        fun syncEngine(database: StockroomDatabase, client: OkHttpClient, clock: Clock): SyncEngine {
            // Nothing syncs without settings, so the placeholder is never contacted.
            val url = BuildConfig.API_URL.ifEmpty { "https://not-set.invalid" }.toHttpUrl()
            // The first request after a quiet spell also has to wake the server and database.
            val patientClient = client.newBuilder().callTimeout(Duration.ofSeconds(30)).build()
            return SyncEngine(database, SyncApi(patientClient, url), clock)
        }
    }
}
