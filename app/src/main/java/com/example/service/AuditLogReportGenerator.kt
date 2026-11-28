package com.example.service

import android.content.Context
import com.example.R
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.ReceiptWidth
import com.example.data.repository.AuditRepository
import com.example.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditLogReportGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auditRepository: AuditRepository,
    private val settingsRepository: SettingsRepository
) {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .withZone(ZoneId.systemDefault())
    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    suspend fun generateReport(
        startEpochMs: Long,
        endEpochMs: Long,
        widthOverride: ReceiptWidth? = null
    ): String {
        val settings = settingsRepository.getCurrentSettings()
        val width = widthOverride ?: settings.receiptWidth
        val logs = auditRepository.getLogsByDateRange(startEpochMs, endEpochMs)
        return formatLogs(
            storeName = settings.storeName,
            storeAddress = settings.storeAddress,
            storePhone = settings.storePhone,
            startEpochMs = startEpochMs,
            endEpochMs = endEpochMs,
            logs = logs,
            receiptWidth = width
        )
    }

    fun formatLogs(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        startEpochMs: Long,
        endEpochMs: Long,
        logs: List<AuditLogEntity>,
        receiptWidth: ReceiptWidth
    ): String {
        val cols = receiptWidth.charactersPerLine
        val divider = "-".repeat(cols)
        val thickDivider = "=".repeat(cols)
        val sb = StringBuilder()

        fun appendCentered(text: String) {
            wrapText(text, cols).forEach { line ->
                val pad = ((cols - line.length) / 2).coerceAtLeast(0)
                sb.append(" ".repeat(pad)).append(line).append('\n')
            }
        }

        fun appendWrapped(text: String) {
            wrapText(text, cols).forEach { line ->
                sb.append(line).append('\n')
            }
        }

        appendCentered(storeName.uppercase())
        if (storeAddress.isNotBlank()) appendCentered(storeAddress)
        if (storePhone.isNotBlank()) appendCentered(storePhone)
        sb.append(thickDivider).append('\n')
        appendCentered(context.getString(R.string.audit_report_title))
        sb.append(thickDivider).append('\n')

        val startLabel = dateFormatter.format(Instant.ofEpochMilli(startEpochMs))
        val endLabel = dateFormatter.format(Instant.ofEpochMilli(endEpochMs))
        val generatedLabel = timestampFormatter.format(Instant.now())

        appendWrapped(context.getString(R.string.audit_report_period, startLabel, endLabel))
        appendWrapped(context.getString(R.string.audit_report_generated, generatedLabel))
        appendWrapped(context.getString(R.string.audit_report_total_entries, logs.size))
        sb.append(divider).append('\n')

        if (logs.isEmpty()) {
            appendWrapped(context.getString(R.string.audit_report_empty))
        } else {
            logs.forEachIndexed { index, entry ->
                val ts = timestampFormatter.format(Instant.ofEpochMilli(entry.createdAtEpochMs))
                appendWrapped("#${index + 1} $ts")
                appendWrapped("WHO : ${entry.actorName} (${entry.actorRole.name})")
                appendWrapped("WHAT: ${entry.action}")
                val targetSuffix = entry.targetId?.let { " #$it" } ?: ""
                appendWrapped("TRGT: ${entry.targetType}$targetSuffix")
                appendWrapped("INFO: ${entry.details}")
                if (index < logs.lastIndex) {
                    sb.append(divider).append('\n')
                }
            }
        }

        sb.append(thickDivider).append('\n')
        appendCentered(context.getString(R.string.audit_report_end))
        sb.append("\n\n")
        return sb.toString()
    }

    private fun wrapText(text: String, maxCols: Int): List<String> {
        val cleaned = text.replace('\r', ' ').replace('\n', ' ').trim()
        if (cleaned.isEmpty()) return listOf("")
        if (cleaned.length <= maxCols) return listOf(cleaned)

        val result = mutableListOf<String>()
        var remaining = cleaned
        while (remaining.length > maxCols) {
            val breakIdx = remaining.lastIndexOf(' ', maxCols)
            if (breakIdx > 0) {
                result += remaining.substring(0, breakIdx).trimEnd()
                remaining = remaining.substring(breakIdx + 1).trimStart()
            } else {
                result += remaining.substring(0, maxCols)
                remaining = remaining.substring(maxCols)
            }
        }
        if (remaining.isNotEmpty()) {
            result += remaining
        }
        return result
    }
}
