package com.example.hardware

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ReceiptWidth
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.preferences.StoreSettings
import com.example.domain.model.SaleWithItems
import com.example.ui.screen.buildPlainReceiptText
import com.example.ui.screen.buildPlainRestockInvoiceText
import com.example.ui.screen.shouldIncludeSignature
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReceiptExportHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private fun ensureReceiptsDir(): File {
        val dir = File(context.cacheDir, "receipts")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun exportReceiptAsPdf(
        saleWithItems: SaleWithItems,
        settings: StoreSettings
    ): Result<Uri> = exportDocumentAsPdf(
        text = buildPlainReceiptText(saleWithItems, settings),
        receiptWidth = settings.receiptWidth,
        includeSignature = shouldIncludeSignature(saleWithItems, settings),
        signatureLabel = settings.signatureLabel,
        includeCustomerSignatureLine = saleWithItems.sale.paymentMethod == PaymentMethod.CREDIT,
        fileNamePrefix = "receipt_${saleWithItems.sale.receiptNumber}"
    )

    suspend fun exportReceiptAsImage(
        saleWithItems: SaleWithItems,
        settings: StoreSettings
    ): Result<Uri> = exportDocumentAsImage(
        text = buildPlainReceiptText(saleWithItems, settings),
        receiptWidth = settings.receiptWidth,
        includeSignature = shouldIncludeSignature(saleWithItems, settings),
        signatureLabel = settings.signatureLabel,
        includeCustomerSignatureLine = saleWithItems.sale.paymentMethod == PaymentMethod.CREDIT,
        fileNamePrefix = "receipt_${saleWithItems.sale.receiptNumber}"
    )

    suspend fun exportRestockInvoiceAsPdf(
        order: RestockOrderEntity,
        supplierName: String?,
        settings: StoreSettings
    ): Result<Uri> = exportDocumentAsPdf(
        text = buildPlainRestockInvoiceText(order, supplierName, settings),
        receiptWidth = settings.receiptWidth,
        includeSignature = true,
        signatureLabel = settings.signatureLabel,
        includeCustomerSignatureLine = false,
        fileNamePrefix = "restock_invoice_PO_${order.id}"
    )

    suspend fun exportRestockInvoiceAsImage(
        order: RestockOrderEntity,
        supplierName: String?,
        settings: StoreSettings
    ): Result<Uri> = exportDocumentAsImage(
        text = buildPlainRestockInvoiceText(order, supplierName, settings),
        receiptWidth = settings.receiptWidth,
        includeSignature = true,
        signatureLabel = settings.signatureLabel,
        includeCustomerSignatureLine = false,
        fileNamePrefix = "restock_invoice_PO_${order.id}"
    )

    private suspend fun exportDocumentAsPdf(
        text: String,
        receiptWidth: ReceiptWidth,
        includeSignature: Boolean,
        signatureLabel: String,
        includeCustomerSignatureLine: Boolean,
        fileNamePrefix: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val lines = text.lines()
            val pageWidth = if (receiptWidth == ReceiptWidth.MM_58) 220 else 310
            val lineHeight = 14
            val padding = 16
            val sigExtraHeight = when {
                includeSignature && includeCustomerSignatureLine -> 98
                includeSignature -> 68
                else -> 0
            }
            val pageHeight = (padding * 2 + lines.size * lineHeight + sigExtraHeight + 24).coerceAtLeast(220)

            val pdf = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdf.startPage(pageInfo)
            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
                isAntiAlias = true
            }
            var y = padding + 10f
            for (line in lines) {
                page.canvas.drawText(line, padding.toFloat(), y, paint)
                y += lineHeight
            }

            if (includeSignature) {
                drawSignatureOnCanvas(
                    canvas = page.canvas,
                    pageWidth = pageWidth.toFloat(),
                    startY = y + 4f,
                    sigMaxWidth = (pageWidth - padding * 2).coerceAtMost(120).toFloat(),
                    sigHeight = 36f,
                    captionTextSize = 8f,
                    signatureLabel = signatureLabel.ifBlank { "Authorized Signature" },
                    includeCustomerLine = includeCustomerSignatureLine
                )
            }

            pdf.finishPage(page)

            val safeName = fileNamePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(ensureReceiptsDir(), "$safeName.pdf")
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }
            pdf.close()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    private suspend fun exportDocumentAsImage(
        text: String,
        receiptWidth: ReceiptWidth,
        includeSignature: Boolean,
        signatureLabel: String,
        includeCustomerSignatureLine: Boolean,
        fileNamePrefix: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val lines = text.lines()
            val widthPx = if (receiptWidth == ReceiptWidth.MM_58) 540 else 760
            val lineHeight = 28
            val padding = 32
            val sigExtraHeight = when {
                includeSignature && includeCustomerSignatureLine -> 220
                includeSignature -> 150
                else -> 0
            }
            val heightPx = (padding * 2 + lines.size * lineHeight + sigExtraHeight + 32).coerceAtLeast(340)

            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 20f
                typeface = Typeface.MONOSPACE
                isAntiAlias = true
            }
            var y = padding + 20f
            for (line in lines) {
                canvas.drawText(line, padding.toFloat(), y, paint)
                y += lineHeight
            }

            if (includeSignature) {
                drawSignatureOnCanvas(
                    canvas = canvas,
                    pageWidth = widthPx.toFloat(),
                    startY = y + 10f,
                    sigMaxWidth = (widthPx - padding * 2).coerceAtMost(280).toFloat(),
                    sigHeight = 84f,
                    captionTextSize = 18f,
                    signatureLabel = signatureLabel.ifBlank { "Authorized Signature" },
                    includeCustomerLine = includeCustomerSignatureLine
                )
            }

            val safeName = fileNamePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(ensureReceiptsDir(), "$safeName.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    private fun drawSignatureOnCanvas(
        canvas: Canvas,
        pageWidth: Float,
        startY: Float,
        sigMaxWidth: Float,
        sigHeight: Float,
        captionTextSize: Float,
        signatureLabel: String,
        includeCustomerLine: Boolean
    ) {
        val signatureBitmap = BitmapFactory.decodeResource(
            context.resources,
            R.drawable.img_authorized_signature
        )
        var cursorY = startY
        if (signatureBitmap != null) {
            val aspect = signatureBitmap.width.toFloat() / signatureBitmap.height.coerceAtLeast(1)
            val drawWidth = (sigHeight * aspect).coerceAtMost(sigMaxWidth)
            val drawHeight = drawWidth / aspect
            val left = (pageWidth - drawWidth) / 2f
            val dest = RectF(left, cursorY, left + drawWidth, cursorY + drawHeight)
            canvas.drawBitmap(signatureBitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
            signatureBitmap.recycle()
            cursorY += drawHeight + captionTextSize * 0.35f
        } else {
            cursorY += sigHeight * 0.6f
        }

        val linePaint = Paint().apply {
            color = Color.DKGRAY
            strokeWidth = (captionTextSize / 12f).coerceAtLeast(1f)
        }
        val lineHalf = sigMaxWidth * 0.55f
        val centerX = pageWidth / 2f
        canvas.drawLine(centerX - lineHalf, cursorY, centerX + lineHalf, cursorY, linePaint)
        cursorY += captionTextSize * 1.15f

        val captionPaint = Paint().apply {
            color = Color.BLACK
            textSize = captionTextSize
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(signatureLabel, centerX, cursorY, captionPaint)

        if (includeCustomerLine) {
            cursorY += captionTextSize * 2.2f
            canvas.drawLine(centerX - lineHalf, cursorY, centerX + lineHalf, cursorY, linePaint)
            cursorY += captionTextSize * 1.15f
            canvas.drawText("Customer Signature", centerX, cursorY, captionPaint)
        }
    }

    fun launchShareUri(
        activityContext: Context,
        uri: Uri,
        mimeType: String,
        title: String
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activityContext.startActivity(Intent.createChooser(intent, title))
    }
}
