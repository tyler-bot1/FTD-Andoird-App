package com.fullthrottlediag.app.di

import com.fullthrottlediag.app.core.repository.VehicleControlRepository
import com.fullthrottlediag.app.core.repository.VehicleControlRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class VehicleModule {

    @Binds
    @Singleton
    abstract fun bindVehicleControlRepository(
        impl: VehicleControlRepositoryImpl,
    ): VehicleControlRepository
}
