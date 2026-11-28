package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class LowStockActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CREATE_RESTOCK_ORDER = "com.example.action.CREATE_RESTOCK_ORDER"
        const val EXTRA_PRODUCT_ID = "extra_product_id"
    }

    @Inject
    lateinit var lowStockAlertService: LowStockAlertService

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CREATE_RESTOCK_ORDER) return
        val productId = intent.getLongExtra(EXTRA_PRODUCT_ID, -1L)
        if (productId <= 0L) return

        val pendingResult = goAsync()
        applicationScope.launch {
            try {
                lowStockAlertService.createQuickRestockOrderFromNotification(productId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
