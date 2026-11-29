package uk.supersort.returns.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.exifinterface.media.ExifInterface
import uk.supersort.returns.ReturnedParcel
import uk.supersort.returns.selfed.SelfedShift
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Builds the daily returns report as an A4 PDF in the cache directory (temporary, for sharing). */
object ReportPdf {

    private const val PAGE_W = 595 // A4 @ 72dpi
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val PHOTO = 150f
    private const val GAP = 12f

    private val ink = Color.rgb(25, 25, 25)
    private val muted = Color.rgb(110, 110, 110)

    private fun text(size: Float, bold: Boolean = false, color: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    fun build(
        context: Context,
        parcels: List<ReturnedParcel>,
        driver: String,
        shift: SelfedShift? = null,
        routeMap: Bitmap? = null,
        date: Date = Date(),
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val dayFile = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(date)
        val file = File(dir, "Returns_$dayFile.pdf")
        val dayLabel = SimpleDateFormat("EEEE d MMMM yyyy", Locale.UK).format(date)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.UK)

        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun newPage() {
            page?.let { finishPage(doc, it, canvas!!, pageNo) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            canvas = page!!.canvas
            y = MARGIN
        }

        newPage()
        // Header
        canvas!!.drawText("Returned parcels report", MARGIN, y + 20f, text(22f, bold = true))
        y += 34f
        canvas!!.drawText(dayLabel, MARGIN, y + 12f, text(13f))
        y += 18f
        if (driver.isNotBlank()) {
            canvas!!.drawText("Driver: $driver", MARGIN, y + 12f, text(13f))
            y += 18f
        }
        canvas!!.drawText("Total parcels returned: ${parcels.size}", MARGIN, y + 12f, text(13f, bold = true))
        y += 24f
        drawRule(canvas!!, y); y += 14f

        if (shift != null) {
            val tf = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm").withZone(ZoneId.of("Europe/London"))
            val c0 = canvas!!
            c0.drawText("Shift", MARGIN, y + 14f, text(15f, bold = true)); y += 24f
            fun row(label: String, value: String) {
                c0.drawText(label, MARGIN, y + 12f, text(11f, color = muted))
                c0.drawText(value, MARGIN + 110f, y + 12f, text(12f, bold = true)); y += 18f
            }
            row("Provider", shift.providerName)
            row("Started", tf.format(shift.startedAt))
            row("Ended", shift.endedAt?.let { tf.format(it) } ?: "In progress")
            row("Hours worked", hm(shift.workedSeconds))
            row("Break time", hm(shift.breakSeconds))
            if (routeMap != null) {
                y += 6f
                val w = PAGE_W - 2 * MARGIN
                val h = w * routeMap.height / routeMap.width
                c0.drawBitmap(routeMap, null, RectF(MARGIN, y, MARGIN + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                y += h + 4f
                c0.drawText("Blue = work, amber = break, red dot = start", MARGIN, y + 10f, text(9f, color = muted))
                y += 16f
                routeMap.recycle()
            }
            y += 4f
            drawRule(c0, y); y += 14f
        }

        val textX = MARGIN + PHOTO + GAP
        val textW = (PAGE_W - MARGIN - textX).toInt()

        parcels.forEachIndexed { i, p ->
            val comment = if (p.comment.isBlank()) null else
                StaticLayout.Builder.obtain(p.comment, 0, p.comment.length, text(11f), textW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            val textHeight = 20f + 18f + 18f + 16f + (comment?.height ?: 0) + 4f
            val blockH = maxOf(PHOTO, textHeight)

            if (y + blockH > PAGE_H - MARGIN - 20f) newPage()
            val c = canvas!!

            // Photo
            val box = RectF(MARGIN, y, MARGIN + PHOTO, y + PHOTO)
            c.drawRect(box, Paint().apply { color = Color.rgb(238, 238, 238) })
            p.photoPath?.let { path -> loadScaled(path, 700)?.let { bmp ->
                val s = minOf(box.width() / bmp.width, box.height() / bmp.height)
                val w = bmp.width * s; val h = bmp.height * s
                val dst = RectF(box.left + (box.width() - w) / 2, box.top + (box.height() - h) / 2,
                    box.left + (box.width() + w) / 2, box.top + (box.height() + h) / 2)
                c.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
            } }

            // Text
            var ty = y
            c.drawText("${i + 1}.  ${p.barcode.ellipsize(34)}", textX, ty + 14f, text(14f, bold = true))
            ty += 20f
            c.drawText("${p.format} · ${timeFmt.format(Date(p.timeMillis))}", textX, ty + 11f, text(10f, color = muted))
            ty += 18f
            c.drawText("Reason:", textX, ty + 12f, text(11f, color = muted))
            c.drawText(p.reason, textX + 46f, ty + 12f, text(12f, bold = true))
            ty += 18f
            if (comment != null) {
                c.drawText("Comments:", textX, ty + 12f, text(11f, color = muted))
                ty += 16f
                c.save(); c.translate(textX, ty); comment.draw(c); c.restore()
            }
            y += blockH + 10f
            drawRule(c, y - 5f, Color.rgb(225, 225, 225))
            y += 5f
        }

        if (parcels.isEmpty()) {
            canvas!!.drawText("No parcels returned.", MARGIN, y + 14f, text(13f, color = muted))
        }

        finishPage(doc, page!!, canvas!!, pageNo)
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun finishPage(doc: PdfDocument, page: PdfDocument.Page, canvas: Canvas, no: Int) {
        canvas.drawText("Page $no", PAGE_W - MARGIN - 40f, PAGE_H - 20f, text(9f, color = muted))
        doc.finishPage(page)
    }

    private fun drawRule(c: Canvas, y: Float, color: Int = Color.rgb(160, 160, 160)) {
        c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, Paint().apply { this.color = color; strokeWidth = 0.8f })
    }

    private fun hm(seconds: Long) = "${seconds / 3600}h ${(seconds % 3600) / 60}m"

    private fun String.ellipsize(max: Int) = if (length <= max) this else take(max - 1) + "…"

    /** Decodes a photo at reduced size and applies its EXIF rotation. */
    fun loadScaled(path: String, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
        bmp.recycle()
        return rotated
    }
}
