package com.firstlimo.finance.utils

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.firstlimo.finance.data.model.ClosingReportData
import com.firstlimo.finance.data.model.TransactionType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.DecimalFormat

/**
 * مولّد تقارير تقفيل حساب فرست ليموزين بصيغة PDF والطباعة المباشرة (RTL)
 */
object ClosingReportPdfHelper {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN * 2).toInt()

    fun generatePdf(context: Context, report: ClosingReportData): File? {
        return try {
            val exportDir = File(context.cacheDir, "exports")
            if (!exportDir.exists()) exportDir.mkdirs()

            val file = File(exportDir, "FirstLimo_Closing_${System.currentTimeMillis()}.pdf")
            val pdfDocument = PdfDocument()
            val formatter = DecimalFormat("#,##0.00")

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas
            var y = MARGIN

            val bgPaint = Paint().apply { color = Color.parseColor("#0F172A") }
            val lightBoxPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
            val highlightBoxPaint = Paint().apply { color = Color.parseColor("#EFF6FF") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }

            fun startNewPage() {
                pdfDocument.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                y = MARGIN
            }

            fun drawRtlText(
                text: String,
                xLeft: Float,
                yTop: Float,
                width: Int,
                size: Float,
                color: Int,
                bold: Boolean = false,
                align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
            ): Float {
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.textSize = size
                    this.color = color
                    this.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                }
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
                    .setAlignment(align)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setLineSpacing(2f, 1.1f)
                    .build()
                canvas.save()
                canvas.translate(xLeft, yTop)
                layout.draw(canvas)
                canvas.restore()
                return layout.height.toFloat()
            }

            // 1. ترويسة التقرير الداكنة الأنيقة
            val headerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 72f)
            canvas.drawRoundRect(headerRect, 12f, 12f, bgPaint)
            drawRtlText(
                text = "تقفيل حساب فرست ليموزين",
                xLeft = MARGIN + 16f,
                yTop = y + 14f,
                width = CONTENT_WIDTH - 32,
                size = 20f,
                color = Color.WHITE,
                bold = true,
                align = Layout.Alignment.ALIGN_CENTER
            )
            val statusSubtitle = if (report.isAlreadyClosed) "تقرير تقفيل معتمد ومحفوظ ✓" else "تقرير مراجعة وتقفيل الحساب"
            drawRtlText(
                text = statusSubtitle,
                xLeft = MARGIN + 16f,
                yTop = y + 44f,
                width = CONTENT_WIDTH - 32,
                size = 11f,
                color = Color.parseColor("#FBBF24"),
                bold = false,
                align = Layout.Alignment.ALIGN_CENTER
            )
            y += 88f

            // 2. بطاقة الفترة الزمنية
            val periodRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 86f)
            canvas.drawRoundRect(periodRect, 10f, 10f, lightBoxPaint)
            canvas.drawRoundRect(periodRect, 10f, 10f, borderPaint)

            var py = y + 10f
            py += drawRtlText(
                text = "الفترة الزمنية:",
                xLeft = MARGIN + 14f,
                yTop = py,
                width = CONTENT_WIDTH - 28,
                size = 12.5f,
                color = Color.parseColor("#1E293B"),
                bold = true
            ) + 4f
            py += drawRtlText(
                text = "من تاريخ/ساعة: ${report.startDateString}  •  ${report.startTimeString}",
                xLeft = MARGIN + 14f,
                yTop = py,
                width = CONTENT_WIDTH - 28,
                size = 11.5f,
                color = Color.parseColor("#334155")
            ) + 2f
            drawRtlText(
                text = "إلى تاريخ/ساعة: ${report.endDateString}  •  ${report.endTimeString}",
                xLeft = MARGIN + 14f,
                yTop = py,
                width = CONTENT_WIDTH - 28,
                size = 11.5f,
                color = Color.parseColor("#334155")
            )
            y += 102f

            // 3. بطاقة ملخص الحساب والمعادلة والصافي النهائي
            val summaryBoxTop = y
            val summaryRect = RectF(MARGIN, summaryBoxTop, PAGE_WIDTH - MARGIN, summaryBoxTop + 178f)
            canvas.drawRoundRect(summaryRect, 10f, 10f, highlightBoxPaint)
            canvas.drawRoundRect(summaryRect, 10f, 10f, borderPaint)

            var sy = summaryBoxTop + 12f
            fun drawRow(label: String, value: String, valueColor: Int, bold: Boolean = false) {
                drawRtlText(
                    text = label,
                    xLeft = MARGIN + 14f,
                    yTop = sy,
                    width = CONTENT_WIDTH - 28,
                    size = if (bold) 14f else 12f,
                    color = if (bold) Color.parseColor("#0F172A") else Color.parseColor("#334155"),
                    bold = bold,
                    align = Layout.Alignment.ALIGN_NORMAL
                )
                drawRtlText(
                    text = value,
                    xLeft = MARGIN + 14f,
                    yTop = sy,
                    width = CONTENT_WIDTH - 28,
                    size = if (bold) 15f else 12.5f,
                    color = valueColor,
                    bold = true,
                    align = Layout.Alignment.ALIGN_OPPOSITE
                )
                sy += if (bold) 26f else 24f
            }

            drawRow(
                label = "إجمالي التحصيل:",
                value = "+ ${formatter.format(report.totalCollection)} ج.م",
                valueColor = Color.parseColor("#059669")
            )
            drawRow(
                label = "إجمالي المصاريف:",
                value = "− ${formatter.format(report.totalExpense)} ج.م",
                valueColor = Color.parseColor("#DC2626")
            )
            drawRow(
                label = "إجمالي الكوميسيون (العمولة):",
                value = "− ${formatter.format(report.totalCommission)} ج.م",
                valueColor = Color.parseColor("#7C3AED")
            )

            canvas.drawLine(MARGIN + 14f, sy + 2f, PAGE_WIDTH - MARGIN - 14f, sy + 2f, dividerPaint)
            sy += 10f

            sy += drawRtlText(
                text = "المعادلة: التحصيل (${formatter.format(report.totalCollection)}) − المصاريف (${formatter.format(report.totalExpense)}) − الكوميسيون (${formatter.format(report.totalCommission)})",
                xLeft = MARGIN + 14f,
                yTop = sy,
                width = CONTENT_WIDTH - 28,
                size = 10.5f,
                color = Color.parseColor("#475569"),
                bold = false
            ) + 10f

            val netColor = if (report.netAmount >= 0) Color.parseColor("#1D4ED8") else Color.parseColor("#DC2626")
            drawRow(
                label = "الصافي النهائي:",
                value = "${formatter.format(report.netAmount)} ج.م",
                valueColor = netColor,
                bold = true
            )

            y = summaryBoxTop + 194f

            // 4. تفاصيل المعاملات المشمولة في الفترة
            if (report.includedTransactions.isNotEmpty()) {
                y += drawRtlText(
                    text = "تفاصيل العمليات في هذه الفترة (${report.includedTransactions.size} عملية):",
                    xLeft = MARGIN,
                    yTop = y,
                    width = CONTENT_WIDTH,
                    size = 13f,
                    color = Color.parseColor("#0F172A"),
                    bold = true
                ) + 8f

                for ((index, tx) in report.includedTransactions.withIndex()) {
                    if (y > PAGE_HEIGHT - 70f) {
                        startNewPage()
                    }
                    val typeColor = when (tx.type) {
                        TransactionType.COLLECTION -> Color.parseColor("#059669")
                        TransactionType.EXPENSE -> Color.parseColor("#DC2626")
                        TransactionType.COMMISSION -> Color.parseColor("#7C3AED")
                        else -> Color.parseColor("#334155")
                    }
                    val sign = if (tx.type == TransactionType.COLLECTION) "+" else "−"
                    val lineLabel = "${index + 1}. ${tx.type.titleArabic} (${tx.dateString} • ${tx.timeString})" +
                        if (tx.notes.isNotBlank()) " - ${tx.notes}" else ""

                    val labelHeight = drawRtlText(
                        text = lineLabel,
                        xLeft = MARGIN + 110f,
                        yTop = y,
                        width = CONTENT_WIDTH - 115,
                        size = 10.5f,
                        color = Color.parseColor("#334155")
                    )
                    drawRtlText(
                        text = "$sign ${formatter.format(tx.amount)} ج.م",
                        xLeft = MARGIN,
                        yTop = y,
                        width = 105,
                        size = 10.5f,
                        color = typeColor,
                        bold = true,
                        align = Layout.Alignment.ALIGN_OPPOSITE
                    )
                    y += maxOf(labelHeight, 16f) + 6f
                    canvas.drawLine(MARGIN, y - 3f, PAGE_WIDTH - MARGIN, y - 3f, dividerPaint)
                }
            }

            pdfDocument.finishPage(page)

            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun sharePdf(context: Context, report: ClosingReportData) {
        val pdfFile = generatePdf(context, report) ?: return
        ExportUtils.shareFile(context, pdfFile, "application/pdf")
    }

    fun printReport(context: Context, report: ClosingReportData) {
        val pdfFile = generatePdf(context, report) ?: return
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "تقفيل_حساب_فرست_ليموزين_${report.endDateString}"

        printManager.print(jobName, object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }, null)
    }
}
