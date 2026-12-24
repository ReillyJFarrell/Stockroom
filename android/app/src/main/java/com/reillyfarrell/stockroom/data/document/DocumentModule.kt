package com.reillyfarrell.stockroom.data.document

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface DocumentModule {
    @Binds
    fun reader(reader: FileReader): DocumentReader

    @Binds
    fun photo(photo: CachedCameraPhoto): CameraPhoto
}
