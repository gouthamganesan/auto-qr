package dev.goutham.autoqr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import kotlin.math.min

/** Only the background changes between looks. The code itself is always black on white. */
enum class Look(val label: String, val background: Int, val band: Int) {
    Auto("Auto", 0xFFF5C400.toInt(), 0xFF15130C.toInt()),
    Night("Night", 0xFF0B0B0A.toInt(), 0xFFF5C400.toInt()),
    Plain("Plain", 0xFFF2F0E8.toInt(), 0xFF15130C.toInt()),
}

class Artwork(private val context: Context) {
    private val face: Typeface = ResourcesCompat.getFont(context, R.font.anek_latin) ?: Typeface.DEFAULT

    /**
     * Lock-screen picture. The card sits as low as it can: notifications stack up under the clock and will
     * cover anything higher, while the fingerprint spot and shortcuts own the bottom. Android also zooms the
     * picture by a few percent, so the sides keep a margin.
     */
    fun wallpaper(qr: UpiQr, look: Look, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(look.background)
        val side = min(width * 0.76f, height * 0.39f / CARD_RATIO)
        val left = (width - side) / 2f
        val top = height * CARD_TOP
        drawCard(canvas, qr, left, top, side, look.band)
        // An auto parked on the card. It sits where notifications land first, so they cover it before the code.
        context.getDrawable(R.drawable.art_auto)?.mutate()?.run {
            setTint(look.band)
            val wide = side * 0.34f
            val right = left + side * 0.94f
            val ground = top - side * EDGE
            setBounds((right - wide).toInt(), (ground - wide * intrinsicHeight / intrinsicWidth).toInt(), right.toInt(), ground.toInt())
            draw(canvas)
        }
        return bitmap
    }

    /** Just the card on white, for printing. */
    fun sticker(qr: UpiQr): Bitmap {
        val side = 1000f
        val margin = 60f
        val bitmap = Bitmap.createBitmap((side + margin * 2).toInt(), (side * CARD_RATIO + margin * 2).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        drawCard(canvas, qr, margin, margin, side, Color.BLACK)
        return bitmap
    }

    private fun drawCard(canvas: Canvas, qr: UpiQr, left: Float, top: Float, side: Float, band: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val card = RectF(left, top, left + side, top + side * CARD_RATIO)
        val radius = side * 0.045f
        // A solid edge keeps the white card findable on a pale background and in print.
        paint.color = band
        val edge = side * EDGE
        canvas.drawRoundRect(RectF(card.left - edge, card.top - edge, card.right + edge, card.bottom + edge), radius + edge, radius + edge, paint)
        paint.color = Color.WHITE
        canvas.drawRoundRect(card, radius, radius, paint)

        drawCode(canvas, qr, left, top, side)

        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.CENTER; color = 0xFF15130C.toInt() }
        val room = side * 0.88f
        val middle = card.centerX()
        val title = qr.name.ifEmpty { qr.id }
        text.fontVariationSettings = "'wght' 700, 'wdth' 88"
        canvas.drawText(fit(title, text, side * 0.092f, side * 0.06f, room), middle, top + side * 1.055f, text)
        if (qr.name.isNotEmpty()) {
            text.fontVariationSettings = "'wght' 500"
            canvas.drawText(fit(qr.id, text, side * 0.052f, side * 0.036f, room), middle, top + side * 1.135f, text)
        }
    }

    private fun drawCode(canvas: Canvas, qr: UpiQr, left: Float, top: Float, side: Float) {
        val grid = QrCodec.encode(qr.payload)
        val cells = grid.size + QUIET * 2
        // Whole pixels only: soft module edges are what makes a dense code slow to scan.
        val cell = (side / cells).toInt().coerceAtLeast(1)
        val inset = (side - cell * grid.size) / 2f
        val x0 = (left + inset).toInt()
        val y0 = (top + inset).toInt()
        val ink = Paint().apply { color = Color.BLACK; isAntiAlias = false }
        for (y in 0 until grid.size) for (x in 0 until grid.size) if (grid[x, y]) {
            val px = (x0 + x * cell).toFloat()
            val py = (y0 + y * cell).toFloat()
            canvas.drawRect(px, py, px + cell, py + cell, ink)
        }
    }

    private fun fit(value: String, paint: TextPaint, largest: Float, smallest: Float, room: Float): String {
        paint.textSize = largest
        val wide = paint.measureText(value)
        if (wide > room) paint.textSize = (largest * room / wide).coerceAtLeast(smallest)
        return TextUtils.ellipsize(value, paint, room, TextUtils.TruncateAt.END).toString()
    }

    companion object {
        private const val QUIET = 4
        private const val EDGE = 0.012f
        private const val CARD_TOP = 0.42f
        private const val CARD_RATIO = 1.18f
    }
}
