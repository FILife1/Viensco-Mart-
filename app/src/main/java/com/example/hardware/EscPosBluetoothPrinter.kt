package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.entity.ReceiptWidth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

@Singleton
class EscPosBluetoothPrinter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    fun hasConnectPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): Result<List<PairedPrinterDevice>> = runCatching {
        if (!hasConnectPermission()) {
            throw SecurityException("Bluetooth Connect permission is required to view paired printers.")
        }
        val manager = context.getSystemService(BluetoothManager::class.java)
        val adapter: BluetoothAdapter = manager?.adapter
            ?: throw IllegalStateException("Bluetooth adapter is unavailable on this device.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth is turned off. Enable Bluetooth to list printers.")
        }
        adapter.bondedDevices.orEmpty()
            .map { device ->
                PairedPrinterDevice(
                    name = device.name ?: "Bluetooth Printer",
                    address = device.address
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun printText(
        printerAddress: String,
        formattedText: String
    ): Result<Unit> = printTextWithSignature(
        printerAddress = printerAddress,
        formattedText = formattedText,
        includeSignature = false,
        signatureLabel = null,
        receiptWidth = ReceiptWidth.MM_58
    )

    @SuppressLint("MissingPermission")
    suspend fun printTextWithSignature(
        printerAddress: String,
        formattedText: String,
        includeSignature: Boolean,
        signatureLabel: String?,
        receiptWidth: ReceiptWidth
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (printerAddress.isBlank()) {
                throw IllegalArgumentException("No printer address configured.")
            }
            if (!hasConnectPermission()) {
                throw SecurityException("Bluetooth Connect permission is required to print.")
            }
            val manager = context.getSystemService(BluetoothManager::class.java)
            val adapter = manager?.adapter
                ?: throw IllegalStateException("Bluetooth adapter is unavailable.")
            if (!adapter.isEnabled) {
                throw IllegalStateException("Bluetooth is turned off.")
            }

            val signatureBytes = if (includeSignature) {
                loadAndEncodeSignature(receiptWidth, signatureLabel ?: "Authorized Signature")
            } else {
                ByteArray(0)
            }

            val device = adapter.getRemoteDevice(printerAddress.trim())
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            try {
                try {
                    adapter.cancelDiscovery()
                } catch (_: SecurityException) {
                    // Discovery cancellation may fail if BLUETOOTH_SCAN was not granted; safe to ignore.
                }
                socket.connect()
                val out = socket.outputStream
                // ESC @ (init), payload, optional raster signature, feed 4 lines, GS V 66 0 (partial cut)
                out.write(byteArrayOf(0x1B, 0x40))
                out.write(formattedText.toByteArray(Charsets.UTF_8))
                if (signatureBytes.isNotEmpty()) {
                    out.write(signatureBytes)
                }
                out.write("\n\n\n\n".toByteArray(Charsets.US_ASCII))
                out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
                out.flush()
            } catch (e: IOException) {
                throw IOException("Could not print to Bluetooth printer ($printerAddress): ${e.message}", e)
            } finally {
                try {
                    socket.close()
                } catch (_: IOException) {
                    // Ignore close error
                }
            }
        }
    }

    private fun loadAndEncodeSignature(width: ReceiptWidth, caption: String): ByteArray {
        val raw = BitmapFactory.decodeResource(context.resources, R.drawable.img_authorized_signature)
            ?: return ByteArray(0)
        val targetWidth = if (width == ReceiptWidth.MM_58) 240 else 320
        val targetHeight = (raw.height.toFloat() * targetWidth / raw.width.coerceAtLeast(1))
            .toInt()
            .coerceIn(48, 160)
        val scaled = Bitmap.createScaledBitmap(raw, targetWidth, targetHeight, true)
        val raster = encodeBitmapToEscPosRaster(scaled)
        if (scaled !== raw) scaled.recycle()
        raw.recycle()

        val out = ByteArrayOutputStream()
        // Center align: ESC a 1
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write(raster)
        out.write("\n------------------------\n".toByteArray(Charsets.US_ASCII))
        out.write("$caption\n".toByteArray(Charsets.UTF_8))
        // Left align: ESC a 0
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        return out.toByteArray()
    }

    internal fun encodeBitmapToEscPosRaster(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val widthBytes = (width + 7) / 8
        val header = byteArrayOf(
            0x1D,
            0x76,
            0x30,
            0x00,
            (widthBytes and 0xFF).toByte(),
            ((widthBytes shr 8) and 0xFF).toByte(),
            (height and 0xFF).toByte(),
            ((height shr 8) and 0xFF).toByte()
        )
        val data = ByteArray(header.size + widthBytes * height)
        System.arraycopy(header, 0, data, 0, header.size)
        var index = header.size
        for (y in 0 until height) {
            for (xByte in 0 until widthBytes) {
                var byteVal = 0
                for (bit in 0 until 8) {
                    val x = xByte * 8 + bit
                    if (x < width) {
                        val pixel = bitmap.getPixel(x, y)
                        val alpha = Color.alpha(pixel)
                        val lum = (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
                        val isBlackDot = alpha >= 128 && lum < 165
                        if (isBlackDot) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                }
                data[index++] = byteVal.toByte()
            }
        }
        return data
    }
}
