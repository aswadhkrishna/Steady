package com.steady.focus.feature.study

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.steady.focus.core.data.PyqPredictionResult
import com.steady.focus.core.data.SavedStudyNote
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StudyPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 44f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 52f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN_X * 2).toInt()

    fun generatePdf(context: Context, note: SavedStudyNote): Result<File> = runCatching {
        val notesDir = File(context.filesDir, "notes").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(notesDir, "steady_note_${note.id}.pdf")

        val document = PdfDocument()
        val writer = A4PageWriter(document)

        val dateText = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(Date(note.createdAtMillis))

        // Header brand & metadata
        writer.drawText(
            text = "STEADY REVISION NOTE  •  ${note.subject.uppercase(Locale.US)}  •  ${note.sourceType.name}  •  $dateText",
            paint = writer.metaPaint,
            spacingAfter = 8f
        )

        // Title
        writer.drawText(
            text = note.title.ifBlank { "Study Note" },
            paint = writer.titlePaint,
            spacingAfter = 6f
        )

        if (note.sourceLabel.isNotBlank()) {
            writer.drawText(
                text = "Source: ${note.sourceLabel}",
                paint = writer.subMetaPaint,
                spacingAfter = 10f
            )
        }

        writer.drawDivider(spacingAfter = 14f)

        val structured = note.structuredNote
        if (structured != null) {
            if (structured.summary.isNotBlank()) {
                writer.drawSectionHeader("SUMMARY")
                writer.drawText(structured.summary, writer.bodyPaint, spacingAfter = 12f)
            }

            if (structured.keyDefinitions.isNotEmpty()) {
                writer.drawSectionHeader("KEY DEFINITIONS")
                structured.keyDefinitions.forEach { def ->
                    writer.drawText(
                        text = "• ${def.term}: ${def.definition}",
                        paint = writer.bodyPaint,
                        spacingAfter = 6f,
                        indentPx = 8
                    )
                }
                writer.advanceY(8f)
            }

            if (structured.revisionPoints.isNotEmpty()) {
                writer.drawSectionHeader("CORE REVISION POINTS")
                structured.revisionPoints.forEach { point ->
                    writer.drawText(
                        text = "• $point",
                        paint = writer.bodyPaint,
                        spacingAfter = 6f,
                        indentPx = 8
                    )
                }
                writer.advanceY(8f)
            }

            if (structured.formulasOrFacts.isNotEmpty()) {
                writer.drawSectionHeader("IMPORTANT FORMULAS & FACTS")
                structured.formulasOrFacts.forEach { item ->
                    writer.drawText(
                        text = "▸ $item",
                        paint = writer.bodyPaint,
                        spacingAfter = 6f,
                        indentPx = 8
                    )
                }
                writer.advanceY(8f)
            }

            if (structured.likelyExamQuestions.isNotEmpty()) {
                writer.drawSectionHeader("LIKELY SHORT EXAM QUESTIONS")
                structured.likelyExamQuestions.forEachIndexed { index, q ->
                    writer.drawText(
                        text = "${index + 1}. $q",
                        paint = writer.bodyPaint,
                        spacingAfter = 6f,
                        indentPx = 8
                    )
                }
            }
        } else {
            val body = note.rawBody.ifBlank { "No note content." }
            body.split("\n").forEach { paragraph ->
                val clean = paragraph.trim()
                if (clean.isEmpty()) {
                    writer.advanceY(6f)
                } else {
                    writer.drawText(clean, writer.bodyPaint, spacingAfter = 6f)
                }
            }
        }

        writer.finishCurrentPage()

        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        outFile
    }

    fun generatePyqPredictionPdf(
        context: Context,
        noteId: String,
        prediction: PyqPredictionResult
    ): File {
        val notesDir = File(context.filesDir, "notes").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(notesDir, "steady_note_${noteId}.pdf")

        val document = PdfDocument()
        val writer = A4PageWriter(document)
        val dateText = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

        writer.drawMintAccentBar(spacingAfter = 10f)

        writer.drawText(
            text = "STEADY PYQ PREDICTOR & ANSWER KEY  •  ${prediction.subject.uppercase(Locale.US)}  •  $dateText",
            paint = writer.metaPaint,
            spacingAfter = 8f
        )

        writer.drawText(
            text = prediction.examTitle.ifBlank { "${prediction.subject} Predicted Paper" },
            paint = writer.titlePaint,
            spacingAfter = 6f
        )

        writer.drawText(
            text = "${prediction.predictedQuestions.size} Predicted Questions • Offline Exam Revision Key",
            paint = writer.subMetaPaint,
            spacingAfter = 10f
        )

        writer.drawDivider(spacingAfter = 14f)

        if (prediction.patternInsight.isNotBlank()) {
            writer.drawSectionHeader("PATTERN INSIGHT")
            writer.drawText(prediction.patternInsight, writer.bodyPaint, spacingAfter = 12f)
        }

        if (prediction.repeatedTopics.isNotEmpty()) {
            writer.drawSectionHeader("HIGH-FREQUENCY TOPICS")
            prediction.repeatedTopics.forEach { topic ->
                writer.drawText(
                    text = "• $topic",
                    paint = writer.bodyPaint,
                    spacingAfter = 5f,
                    indentPx = 8
                )
            }
            writer.advanceY(10f)
        }

        val tiers = listOf("1-2 Marks", "3-4 Marks", "6-8 Marks")
        var questionIndex = 1
        tiers.forEach { tier ->
            val tierQuestions = prediction.predictedQuestions.filter { it.marksTier == tier }
            if (tierQuestions.isNotEmpty()) {
                writer.drawSectionHeader("PREDICTED QUESTIONS — ${tier.uppercase(Locale.US)}")
                tierQuestions.forEach { q ->
                    writer.drawText(
                        text = "Q$questionIndex. [${q.probability}] ${q.question}",
                        paint = writer.questionPaint,
                        spacingAfter = 4f
                    )
                    if (q.whyLikely.isNotBlank()) {
                        writer.drawText(
                            text = "Why Likely: ${q.whyLikely}",
                            paint = writer.subMetaPaint,
                            spacingAfter = 4f,
                            indentPx = 10
                        )
                    }
                    writer.drawText(
                        text = "Answer: ${q.modelAnswer}",
                        paint = writer.bodyPaint,
                        spacingAfter = 10f,
                        indentPx = 10
                    )
                    questionIndex++
                }
            }
        }

        val remainingQuestions = prediction.predictedQuestions.filter { it.marksTier !in tiers }
        if (remainingQuestions.isNotEmpty()) {
            writer.drawSectionHeader("ADDITIONAL PREDICTED QUESTIONS")
            remainingQuestions.forEach { q ->
                writer.drawText(
                    text = "Q$questionIndex. [${q.probability} • ${q.marksTier}] ${q.question}",
                    paint = writer.questionPaint,
                    spacingAfter = 4f
                )
                if (q.whyLikely.isNotBlank()) {
                    writer.drawText(
                        text = "Why Likely: ${q.whyLikely}",
                        paint = writer.subMetaPaint,
                        spacingAfter = 4f,
                        indentPx = 10
                    )
                }
                writer.drawText(
                    text = "Answer: ${q.modelAnswer}",
                    paint = writer.bodyPaint,
                    spacingAfter = 10f,
                    indentPx = 10
                )
                questionIndex++
            }
        }

        writer.finishCurrentPage()

        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }

    fun openPdf(context: Context, pdfPath: String) {
        val file = File(pdfPath)
        if (!file.exists()) {
            Toast.makeText(context, "PDF file not found.", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open Study PDF"))
        }.onFailure {
            Toast.makeText(context, "No PDF viewer app found on device.", Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePdf(context: Context, pdfPath: String, title: String) {
        val file = File(pdfPath)
        if (!file.exists()) {
            Toast.makeText(context, "PDF file not found.", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Study PDF"))
        }.onFailure {
            Toast.makeText(context, "Unable to share PDF.", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyPdfToUri(context: Context, pdfPath: String, destUri: Uri): Result<Unit> = runCatching {
        val file = File(pdfPath)
        require(file.exists()) { "PDF file does not exist." }
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            file.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: error("Could not open destination stream.")
    }

    fun deletePdfFile(pdfPath: String) {
        if (pdfPath.isBlank()) return
        runCatching {
            val file = File(pdfPath)
            if (file.exists()) file.delete()
        }
    }

    private class A4PageWriter(private val document: PdfDocument) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var cursorY = MARGIN_TOP

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 139, 94)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val subMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 108, 120)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 28)
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 118, 82)
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(32, 36, 44)
            textSize = 11.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val questionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 28)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        private val mintBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(46, 196, 134)
        }

        private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 222, 228)
            strokeWidth = 1f
        }

        private val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(130, 136, 148)
            textSize = 9f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        init {
            startNewPage()
        }

        private fun startNewPage() {
            finishCurrentPage()
            pageNumber += 1
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = document.startPage(pageInfo)
            currentPage = page
            canvas = page.canvas.apply {
                drawColor(Color.WHITE)
            }
            cursorY = MARGIN_TOP
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = canvas ?: return
            c.drawText(
                "Steady • Page $pageNumber",
                MARGIN_X,
                PAGE_HEIGHT - 24f,
                footerPaint
            )
            document.finishPage(page)
            currentPage = null
            canvas = null
        }

        fun advanceY(delta: Float) {
            cursorY += delta
        }

        fun drawMintAccentBar(spacingAfter: Float = 10f) {
            ensureSpace(spacingAfter + 6f)
            canvas?.drawRect(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY + 3f, mintBarPaint)
            cursorY += 3f + spacingAfter
        }

        fun drawDivider(spacingAfter: Float = 10f) {
            ensureSpace(spacingAfter + 4f)
            canvas?.drawLine(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY, dividerPaint)
            cursorY += spacingAfter
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(34f)
            drawText(title, sectionPaint, spacingAfter = 6f)
        }

        fun drawText(
            text: String,
            paint: TextPaint,
            spacingAfter: Float = 6f,
            indentPx: Int = 0
        ) {
            if (text.isBlank()) return
            val maxWidth = (CONTENT_WIDTH - indentPx).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2.5f, 1.12f)
                .setIncludePad(false)
                .build()

            val neededHeight = layout.height.toFloat()
            if (cursorY + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM && cursorY > MARGIN_TOP + 20f) {
                startNewPage()
            }

            val c = canvas ?: return
            c.save()
            c.translate(MARGIN_X + indentPx, cursorY)
            layout.draw(c)
            c.restore()
            cursorY += neededHeight + spacingAfter
        }

        private fun ensureSpace(neededHeight: Float) {
            if (cursorY + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }
    }
}
