package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserRole
import com.example.data.repository.InventoryRepository
import com.example.domain.model.LowStockAlertItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LowStockAlertService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val inventoryRepository: InventoryRepository,
    @ApplicationScope private val applicationScope: CoroutineScope
) {

    companion object {
        const val CHANNEL_ID = "viensco_low_stock_alerts"
        private const val SUMMARY_NOTIFICATION_ID = 4100
        private const val BASE_PRODUCT_NOTIFICATION_ID = 4200
        const val EXTRA_NAVIGATE_RESTOCK_PRODUCT_ID = "extra_navigate_restock_product_id"
    }

    private val _alerts = MutableStateFlow<List<LowStockAlertItem>>(emptyList())
    val alerts: StateFlow<List<LowStockAlertItem>> = _alerts.asStateFlow()

    private val notifiedSignatureByProduct = mutableMapOf<Long, Int>()
    private var monitoringJob: Job? = null

    fun startMonitoring() {
        if (monitoringJob?.isActive == true) return
        ensureNotificationChannel()
        monitoringJob = applicationScope.launch {
            combine(
                inventoryRepository.observeLowStockProducts(),
                inventoryRepository.observeOpenRestockProductIds()
            ) { lowStockProducts, openRestockIds ->
                val openSet = openRestockIds.toSet()
                lowStockProducts.map { product ->
                    val suggestedQty = computeSuggestedOrderQty(product)
                    LowStockAlertItem(
                        product = product,
                        hasOpenRestockOrder = product.id in openSet,
                        suggestedOrderQty = suggestedQty
                    )
                }
            }
                .catch { /* Keep service alive on transient DB reads */ }
                .collect { items ->
                    _alerts.value = items
                    syncNotifications(items)
                }
        }
    }

    suspend fun createQuickRestockOrder(
        productId: Long,
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole
    ): Long {
        val product = inventoryRepository.getProductById(productId)
            ?: throw IllegalArgumentException("Product #$productId not found.")
        val suggestedQty = computeSuggestedOrderQty(product)
        val orderId = inventoryRepository.createRestockOrder(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            productId = productId,
            requestedQty = suggestedQty,
            supplierId = null,
            notes = context.getString(R.string.restock_order_created_note)
        )
        cancelNotificationForProduct(productId)
        return orderId
    }

    suspend fun createQuickRestockOrderFromNotification(productId: Long): Long? {
        val product = inventoryRepository.getProductById(productId) ?: return null
        val suggestedQty = computeSuggestedOrderQty(product)
        val orderId = inventoryRepository.createRestockOrder(
            actorUserId = 0L,
            actorName = "System Notification Action",
            actorRole = UserRole.ADMIN,
            productId = productId,
            requestedQty = suggestedQty,
            supplierId = null,
            notes = context.getString(R.string.restock_order_created_note)
        )
        cancelNotificationForProduct(productId)
        return orderId
    }

    fun computeSuggestedOrderQty(product: ProductEntity): Int {
        val targetStock = (product.lowStockThreshold * 2).coerceAtLeast(10)
        return (targetStock - product.stockQty).coerceAtLeast(1)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_low_stock_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_low_stock_description)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun syncNotifications(items: List<LowStockAlertItem>) {
        val currentIds = items.map { it.product.id }.toSet()
        val staleIds = notifiedSignatureByProduct.keys.filter { it !in currentIds }
        staleIds.forEach { productId ->
            cancelNotificationForProduct(productId)
            notifiedSignatureByProduct.remove(productId)
        }

        val unacknowledged = items.filter { !it.hasOpenRestockOrder }
        if (unacknowledged.isEmpty()) {
            NotificationManagerCompat.from(context).cancel(SUMMARY_NOTIFICATION_ID)
            return
        }

        if (!hasNotificationPermission()) return

        val manager = NotificationManagerCompat.from(context)
        try {
            for (item in unacknowledged) {
                val product = item.product
                val previousQty = notifiedSignatureByProduct[product.id]
                if (previousQty == null || product.stockQty < previousQty) {
                    val notification = buildProductNotification(product)
                    manager.notify(BASE_PRODUCT_NOTIFICATION_ID + product.id.toInt(), notification)
                    notifiedSignatureByProduct[product.id] = product.stockQty
                }
            }
            if (unacknowledged.size > 1) {
                val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle(
                        context.getString(R.string.notif_low_stock_summary_title, unacknowledged.size)
                    )
                    .setContentText(context.getString(R.string.notif_low_stock_summary_body))
                    .setGroup(CHANNEL_ID)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .build()
                manager.notify(SUMMARY_NOTIFICATION_ID, summary)
            }
        } catch (_: SecurityException) {
            // Permission may be revoked asynchronously by the user.
        }
    }

    private fun buildProductNotification(product: ProductEntity) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.notif_low_stock_title, product.name))
            .setContentText(
                context.getString(
                    R.string.notif_low_stock_body,
                    product.stockQty,
                    product.lowStockThreshold
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(CHANNEL_ID)
            .setAutoCancel(true)
            .setContentIntent(createOpenDashboardPendingIntent(product.id))
            .addAction(
                0,
                context.getString(R.string.action_create_restock_order),
                createRestockActionPendingIntent(product.id)
            )
            .build()

    private fun createOpenDashboardPendingIntent(productId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAVIGATE_RESTOCK_PRODUCT_ID, productId)
        }
        return PendingIntent.getActivity(
            context,
            productId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createRestockActionPendingIntent(productId: Long): PendingIntent {
        val intent = Intent(context, LowStockActionReceiver::class.java).apply {
            action = LowStockActionReceiver.ACTION_CREATE_RESTOCK_ORDER
            putExtra(LowStockActionReceiver.EXTRA_PRODUCT_ID, productId)
        }
        return PendingIntent.getBroadcast(
            context,
            (10_000 + productId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelNotificationForProduct(productId: Long) {
        NotificationManagerCompat.from(context)
            .cancel(BASE_PRODUCT_NOTIFICATION_ID + productId.toInt())
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
