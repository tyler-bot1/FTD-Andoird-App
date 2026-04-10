package com.fullthrottlediag.app.di

import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ObdBluetoothEntryPoint {
    fun obdBluetoothService(): ObdBluetoothService
}
