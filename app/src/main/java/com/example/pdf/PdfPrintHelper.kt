package com.example.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.model.MistakeEntity
import com.example.model.VariantQuestion
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfPrintHelper {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val type = Types.newParameterizedType(List::class.java, VariantQuestion::class.java)
    private val variantAdapter = moshi.adapter<List<VariantQuestion>>(type)

    fun printOrSavePdf(
        context: Context,
        mistakes: List<MistakeEntity>,
        includeAnswers: Boolean = true,
        onlyVariants: Boolean = false
    ) {
        if (mistakes.isEmpty()) {
            Toast.makeText(context, "请先选择需要打印的错题", Toast.LENGTH_SHORT).show()
            return
        }

        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager != null) {
            val jobName = "错题举一反三特训本_${SimpleDateFormat("MMdd_HHmm", Locale.getDefault()).format(Date())}"
            printManager.print(
                jobName,
                MistakePdfDocumentAdapter(context, mistakes, includeAnswers, onlyVariants),
                PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setMinMargins(PrintAttributes.Margins(0, 0, 0, 0))
                    .build()
            )
        } else {
            // Save file directly and trigger view intent
            val pdfFile = generatePdfFile(context, mistakes, includeAnswers, onlyVariants)
            if (pdfFile != null) {
                openPdfFile(context, pdfFile)
            }
        }
    }

    fun generatePdfFile(
        context: Context,
        mistakes: List<MistakeEntity>,
        includeAnswers: Boolean = true,
        onlyVariants: Boolean = false
    ): File? {
        val document = createPdfDocument(mistakes, includeAnswers, onlyVariants)
        val file = File(context.cacheDir, "错题打印特训_${System.currentTimeMillis()}.pdf")
        return try {
            FileOutputStream(file).use { out ->
                document.writeTo(out)
            }
            document.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            document.close()
            null
        }
    }

    private fun openPdfFile(context: Context, file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "已生成 PDF: ${file.name}", Toast.LENGTH_LONG).show()
        }
    }

    private fun createPdfDocument(
        mistakes: List<MistakeEntity>,
        includeAnswers: Boolean,
        onlyVariants: Boolean
    ): PdfDocument {
        val pdfDoc = PdfDocument()

        // Page size A4 @ 72 dpi: 595 x 842 points
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = pdfDoc.startPage(pageInfo)
        var canvas = page.canvas

        // Paint setup
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = Color.BLACK
            textSize = 11f
        }
        val titlePaint = Paint().apply {
            isAntiAlias = true
            color = Color.rgb(24, 60, 108) // Deep Blue Accent
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint().apply {
            isAntiAlias = true
            color = Color.rgb(100, 116, 139)
            textSize = 10f
        }
        val headerTagPaint = Paint().apply {
            isAntiAlias = true
            color = Color.rgb(37, 99, 235)
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boxPaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = Color.rgb(226, 232, 240)
        }
        val bgBoxPaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.rgb(248, 250, 252)
        }
        val pillBgPaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.rgb(239, 246, 255)
        }

        var currentY = margin

        // Draw Document Header on Page 1
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        canvas.drawText("错题举一反三专项巩固打印卷", margin, currentY + 18, titlePaint)
        currentY += 28
        val docSubtitle = "包含错题: ${mistakes.size} 道 | 生成时间: $dateStr | 排版模式: ${if (includeAnswers) "完整解析卷" else "学生自测空白卷"}"
        canvas.drawText(docSubtitle, margin, currentY + 10, subtitlePaint)
        currentY += 18

        // Draw divider line
        val linePaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 1.5f
        }
        canvas.drawLine(margin, currentY, (pageWidth - margin).toFloat(), currentY, linePaint)
        currentY += 16

        for ((index, mistake) in mistakes.withIndex()) {
            val variants = try {
                variantAdapter.fromJson(mistake.variantsJson) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }

            // Check if page overflow
            val estimatedBlockHeight = 150f
            if (currentY + estimatedBlockHeight > pageHeight - margin - 30) {
                drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
                pdfDoc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = pdfDoc.startPage(pageInfo)
                canvas = page.canvas
                currentY = margin
            }

            // Draw Mistake Header Card
            val headerRect = RectF(margin, currentY, pageWidth - margin, currentY + 28)
            canvas.drawRoundRect(headerRect, 6f, 6f, bgBoxPaint)
            canvas.drawRoundRect(headerRect, 6f, 6f, boxPaint)

            canvas.drawText("【错题 ${index + 1}】[${mistake.subject}]", margin + 10, currentY + 18, headerTagPaint)
            canvas.drawText("考点: ${mistake.knowledgePoint}", margin + 160, currentY + 18, textPaint)
            currentY += 36

            if (!onlyVariants) {
                // Draw Original Question Text
                val origTitlePaint = Paint(textPaint).apply {
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("原题重现：", margin + 5, currentY + 12, origTitlePaint)
                currentY += 16

                val origLines = wrapText(mistake.originalQuestion, textPaint, pageWidth - margin * 2 - 20)
                for (line in origLines) {
                    if (currentY + 14 > pageHeight - margin - 30) {
                        drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
                        pdfDoc.finishPage(page)
                        pageNum++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                        page = pdfDoc.startPage(pageInfo)
                        canvas = page.canvas
                        currentY = margin
                    }
                    canvas.drawText(line, margin + 10, currentY + 10, textPaint)
                    currentY += 14
                }
                currentY += 8
            }

            // Draw 3 Variant Questions
            for ((vIdx, variant) in variants.withIndex()) {
                if (currentY + 80 > pageHeight - margin - 30) {
                    drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
                    pdfDoc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = pdfDoc.startPage(pageInfo)
                    canvas = page.canvas
                    currentY = margin
                }

                val varHeaderPaint = Paint(textPaint).apply {
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    color = Color.rgb(15, 23, 42)
                }

                canvas.drawText("举一反三 (${vIdx + 1}): ${variant.title}", margin + 5, currentY + 12, varHeaderPaint)
                currentY += 16

                val varLines = wrapText(variant.question, textPaint, pageWidth - margin * 2 - 20)
                for (line in varLines) {
                    if (currentY + 14 > pageHeight - margin - 30) {
                        drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
                        pdfDoc.finishPage(page)
                        pageNum++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                        page = pdfDoc.startPage(pageInfo)
                        canvas = page.canvas
                        currentY = margin
                    }
                    canvas.drawText(line, margin + 10, currentY + 10, textPaint)
                    currentY += 14
                }

                if (includeAnswers) {
                    currentY += 4
                    val ansBoxBg = RectF(margin + 10, currentY, pageWidth - margin - 10, currentY + 22)
                    canvas.drawRoundRect(ansBoxBg, 4f, 4f, pillBgPaint)

                    val ansPaint = Paint(textPaint).apply {
                        color = Color.rgb(30, 64, 175)
                        textSize = 9.5f
                    }
                    canvas.drawText("易错提醒: ${variant.errorPitfalls}", margin + 16, currentY + 14, ansPaint)
                    currentY += 28

                    val solTitlePaint = Paint(textPaint).apply {
                        color = Color.rgb(71, 85, 105)
                        textSize = 10f
                    }
                    val solLines = wrapText("【解析】 " + variant.solution, solTitlePaint, pageWidth - margin * 2 - 20)
                    for (line in solLines) {
                        if (currentY + 14 > pageHeight - margin - 30) {
                            drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
                            pdfDoc.finishPage(page)
                            pageNum++
                            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                            page = pdfDoc.startPage(pageInfo)
                            canvas = page.canvas
                            currentY = margin
                        }
                        canvas.drawText(line, margin + 12, currentY + 10, solTitlePaint)
                        currentY += 14
                    }
                } else {
                    // Blank space for student answer
                    currentY += 40
                }

                currentY += 8
            }

            // Divider between mistakes
            currentY += 6
            canvas.drawLine(margin, currentY, (pageWidth - margin).toFloat(), currentY, boxPaint)
            currentY += 14
        }

        drawFooter(canvas, pageNum, pageWidth, pageHeight, margin, subtitlePaint)
        pdfDoc.finishPage(page)

        return pdfDoc
    }

    private fun drawFooter(
        canvas: Canvas,
        pageNum: Int,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        paint: Paint
    ) {
        val footerY = pageHeight - margin / 2
        val footerText = "错题举一反三打印机生成 — 第 $pageNum 页"
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(footerText, (pageWidth / 2).toFloat(), footerY, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val count = paint.breakText(text, start, text.length, true, maxWidth, null)
            lines.add(text.substring(start, start + count))
            start += count
        }
        return lines
    }

    private class MistakePdfDocumentAdapter(
        private val context: Context,
        private val mistakes: List<MistakeEntity>,
        private val includeAnswers: Boolean,
        private val onlyVariants: Boolean
    ) : PrintDocumentAdapter() {

        private var pdfDocument: PdfDocument? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }

            pdfDocument = createPdfDocument(mistakes, includeAnswers, onlyVariants)
            val info = PrintDocumentInfo.Builder("错题举一反三特训本.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pdfDocument?.pages?.size ?: 1)
                .build()

            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            val doc = pdfDocument ?: return
            try {
                FileOutputStream(destination?.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.message)
            } finally {
                doc.close()
            }
        }
    }
}
