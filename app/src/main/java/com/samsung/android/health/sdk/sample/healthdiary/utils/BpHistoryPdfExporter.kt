package com.samsung.android.health.sdk.sample.healthdiary.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BPHistoryReading
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a tabular PDF with the most-recent blood-pressure measurements
 * and exposes it to the user via the share / open intent.
 *
 * - Sorted: most recent first (callers should pass readings already sorted).
 * - Saved into the public `Downloads/` directory using MediaStore on API 29+
 *   and `Environment.getExternalStoragePublicDirectory` on older versions.
 * - Layout: A4-ish (595 x 842 pt, single page can flow into N pages).
 */
object BpHistoryPdfExporter {

    private const val TAG = "BpHistoryPdfExporter"

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val ROW_HEIGHT = 22f
    private const val HEADER_HEIGHT = 26f
    private const val PROVIDER_AUTHORITY_SUFFIX = ".fileprovider"

    /**
     * Result of an export. `uri` is content:// when saved through MediaStore,
     * file:// otherwise. `displayName` is the file name shown to the user.
     */
    data class ExportResult(
        val uri: Uri,
        val displayName: String,
    )

    /**
     * Generate the PDF and return its Uri. Throws on I/O failure.
     */
    fun export(
        context: Context,
        readings: List<BPHistoryReading>,
        patientName: String?,
    ): ExportResult {
        val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safeName = (patientName ?: "mis-mediciones")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "paciente" }
        val displayName = "historial_presion_${safeName}_${dateStamp}.pdf"

        val document = buildDocument(readings, patientName)
        return try {
            val uri = writeToDownloads(context, document, displayName)
            ExportResult(uri = uri, displayName = displayName)
        } finally {
            document.close()
        }
    }

    /**
     * Convenience wrapper that exports the PDF and then fires a system
     * "share/open" chooser so the user can immediately save/share it.
     */
    fun exportAndShare(
        context: Context,
        readings: List<BPHistoryReading>,
        patientName: String?,
    ): ExportResult {
        val result = export(context, readings, patientName)
        try {
            val shareIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(result.uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Abrir historial PDF")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.w(TAG, "Could not launch viewer for ${result.uri}", e)
        }
        return result
    }

    // ---- internal helpers ---------------------------------------------------

    private fun buildDocument(
        readings: List<BPHistoryReading>,
        patientName: String?,
    ): PdfDocument {
        val document = PdfDocument()

        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 16f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 10f
        }
        val headerPaint = Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 10f
            isFakeBoldText = true
        }
        val headerBgPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1F6FEB")
        }
        val cellPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 10f
        }
        val zebraPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#F4F7FB")
        }
        val crisisPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#D32F2F")
            textSize = 10f
            isFakeBoldText = true
        }

        // Columns: Fecha | Hora | Sistólica | Diastólica | Pulso | Clasificación
        val columns = listOf(
            ColumnSpec("Fecha", 90f),
            ColumnSpec("Hora", 50f),
            ColumnSpec("Sistólica", 65f),
            ColumnSpec("Diastólica", 65f),
            ColumnSpec("Pulso", 50f),
            ColumnSpec("Clasificación", 200f),
        )

        val generatedAt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("es", "ES")).format(Date())
        val titleText = if (patientName.isNullOrBlank())
            "Historial de Presión Arterial"
        else
            "Historial de Presión Arterial — $patientName"
        val subtitleText = "Generado: $generatedAt · Mediciones: ${readings.size} (más recientes primero)"

        val rowsPerPage = ((PAGE_HEIGHT - 2 * MARGIN - 60f - HEADER_HEIGHT) / ROW_HEIGHT).toInt()
        val totalPages = maxOf(1, (readings.size + rowsPerPage - 1) / rowsPerPage)

        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            // Title
            canvas.drawText(titleText, MARGIN, MARGIN + 16f, titlePaint)
            canvas.drawText(subtitleText, MARGIN, MARGIN + 32f, subtitlePaint)

            // Header row
            val tableTop = MARGIN + 50f
            var x = MARGIN
            canvas.drawRect(MARGIN, tableTop, MARGIN + columns.sumOf { it.width.toDouble() }.toFloat(), tableTop + HEADER_HEIGHT, headerBgPaint)
            for (col in columns) {
                canvas.drawText(col.title, x + 6f, tableTop + 17f, headerPaint)
                x += col.width
            }

            // Body rows
            val fromIndex = pageIndex * rowsPerPage
            val toIndex = minOf(readings.size, fromIndex + rowsPerPage)
            val pageRows = readings.subList(fromIndex, toIndex)

            var rowY = tableTop + HEADER_HEIGHT
            pageRows.forEachIndexed { idx, reading ->
                val zebra = idx % 2 == 1
                if (zebra) {
                    canvas.drawRect(
                        MARGIN,
                        rowY,
                        MARGIN + columns.sumOf { it.width.toDouble() }.toFloat(),
                        rowY + ROW_HEIGHT,
                        zebraPaint,
                    )
                }

                val cells = listOf(
                    reading.formattedDate,
                    reading.formattedTime,
                    reading.systolic.toString(),
                    reading.diastolic.toString(),
                    reading.pulse?.toString() ?: "—",
                    if (reading.isCrisis) "⚠ ${reading.classificationLabel}" else reading.classificationLabel,
                )
                var cx = MARGIN
                for ((i, value) in cells.withIndex()) {
                    val paint = if (i == 5 && reading.isCrisis) crisisPaint else cellPaint
                    canvas.drawText(value, cx + 6f, rowY + 15f, paint)
                    cx += columns[i].width
                }
                rowY += ROW_HEIGHT
            }

            // Page footer
            val footer = "Página ${pageIndex + 1} de $totalPages"
            canvas.drawText(footer, MARGIN, PAGE_HEIGHT - MARGIN, subtitlePaint)

            document.finishPage(page)
        }

        return document
    }

    private fun writeToDownloads(
        context: Context,
        document: PdfDocument,
        displayName: String,
    ): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeViaMediaStore(context, document, displayName)
        } else {
            writeToLegacyDownloads(context, document, displayName)
        }
    }

    private fun writeViaMediaStore(
        context: Context,
        document: PdfDocument,
        displayName: String,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create download entry")

        resolver.openOutputStream(uri)?.use { document.writeTo(it) }
            ?: throw IllegalStateException("Could not open output stream for $uri")

        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private fun writeToLegacyDownloads(
        context: Context,
        document: PdfDocument,
        displayName: String,
    ): Uri {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloads.exists()) downloads.mkdirs()
        val file = File(downloads, displayName)
        FileOutputStream(file).use { document.writeTo(it) }
        val authority = context.packageName + PROVIDER_AUTHORITY_SUFFIX
        return try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: Exception) {
            // FileProvider not configured — fall back to file:// (only for old API levels)
            Uri.fromFile(file)
        }
    }

    private data class ColumnSpec(val title: String, val width: Float)
}
