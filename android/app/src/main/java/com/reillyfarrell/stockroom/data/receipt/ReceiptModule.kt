package com.reillyfarrell.stockroom.data.receipt

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface ReceiptModule {
    @Binds
    fun photo(photo: CachedReceiptPhoto): ReceiptPhoto
}
