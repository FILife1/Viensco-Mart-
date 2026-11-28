package com.example

import android.app.Application
import com.example.service.LowStockAlertService
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VienscoMartApp : Application() {

    @Inject
    lateinit var lowStockAlertService: LowStockAlertService

    override fun onCreate() {
        super.onCreate()
        lowStockAlertService.startMonitoring()
    }
}
