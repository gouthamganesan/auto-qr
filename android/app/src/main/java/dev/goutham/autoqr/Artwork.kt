package dev.goutham.autoqr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import kotlin.math.min

/**
 * One strong colour each, with a single shape rising behind the card in quieter tones of it, so the clock
 * and notifications stay readable. The code itself is always black on white.
 */
enum class Look(@StringRes val label: Int, val background: Int, val shape: List<Int>, val auto: Int) {
    /** A low sun. */
    Marigold(R.string.look_marigold, 0xFFFFA800.toInt(), listOf(0xFFFFBF3D.toInt()), 0xFF1B1403.toInt()),

    /** The eye of a feather. */
    Peacock(R.string.look_peacock, 0xFF007F7A.toInt(), listOf(0xFF0E968E.toInt(), 0xFF27B5A2.toInt(), 0xFF0B4C8C.toInt()), 0xFFFFF1D0.toInt()),

    /** A flower opening. */
    Rani(R.string.look_rani, 0xFFD4126A.toInt(), listOf(0xFFE33A85.toInt(), 0xFFEE5C9C.toInt()), 0xFFFFF1D0.toInt()),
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
        drawShape(canvas, look, width / 2f, top, width.toFloat())
        drawCard(canvas, qr, left, top, side, edge = null)
        // An auto parked on the card. It sits where notifications land first, so they cover it before the code.
        context.getDrawable(R.drawable.art_auto)?.mutate()?.run {
            setTint(look.auto)
            val wide = side * 0.34f
            val right = left + side * 0.94f
            val ground = top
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
        drawCard(canvas, qr, margin, margin, side, edge = Color.BLACK)
        return bitmap
    }

    /** The top half shows above the card; the card hides the rest. */
    private fun drawShape(canvas: Canvas, look: Look, x: Float, y: Float, width: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (look) {
            Look.Marigold -> { paint.color = look.shape[0]; canvas.drawCircle(x, y, width * 0.40f, paint) }
            Look.Peacock -> look.shape.forEachIndexed { i, tone -> paint.color = tone; canvas.drawCircle(x, y, width * (0.44f - i * 0.12f), paint) }
            Look.Rani -> look.shape.forEachIndexed { ring, tone ->
                paint.color = tone
                val long = width * (0.46f - ring * 0.12f)
                val wide = width * (0.115f - ring * 0.02f)
                for (i in 0..6) {
                    canvas.save()
                    canvas.rotate(-90f + i * 30f, x, y)
                    canvas.drawPath(Path().apply {
                        moveTo(x, y)
                        cubicTo(x - wide * 1.5f, y - long * 0.45f, x - wide, y - long * 0.8f, x, y - long)
                        cubicTo(x + wide, y - long * 0.8f, x + wide * 1.5f, y - long * 0.45f, x, y)
                    }, paint)
                    canvas.restore()
                }
            }
        }
    }

    private fun drawCard(canvas: Canvas, qr: UpiQr, left: Float, top: Float, side: Float, edge: Int?) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val card = RectF(left, top, left + side, top + side * CARD_RATIO)
        val radius = side * 0.045f
        if (edge != null) {
            // Printed on white paper, the card needs an outline to cut along.
            val line = side * EDGE
            paint.color = edge
            canvas.drawRoundRect(RectF(card.left - line, card.top - line, card.right + line, card.bottom + line), radius + line, radius + line, paint)
        }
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
