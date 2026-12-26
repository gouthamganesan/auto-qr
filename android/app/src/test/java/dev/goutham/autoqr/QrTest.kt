package dev.goutham.autoqr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QrTest {
    private val plain = "upi://pay?pa=test.driver@okexample&pn=Test%20Driver&cu=INR"
    private val signed = "upi://pay?ver=01&mode=01&pa=shop.0001@examplebank&pn=Test+Auto%20%26%20Sons&mc=4121&tr=EX12345678901234567890&cu=INR&qrMedium=04&sign=MEUCIQDexampleSignature%2Babc%2Fdef0123456789ABCDEFexampleSignature%3D%3D"

    @Test fun readsNameAndId() {
        val qr = UpiQr.parse(signed)!!
        assertEquals("Test Auto & Sons", qr.name)
        assertEquals("shop.0001@examplebank", qr.id)
        assertEquals(signed, qr.payload)
        assertNull(qr.fixedAmount)
    }

    @Test fun flagsFixedAmountButNotZero() {
        assertEquals("120.00", UpiQr.parse("$plain&am=120.00")!!.fixedAmount)
        assertNull(UpiQr.parse("$plain&am=0")!!.fixedAmount)
    }

    @Test fun refusesAnythingElse() {
        assertNull(UpiQr.parse("https://example.com/?pa=a@b"))
        assertNull(UpiQr.parse("upi://pay?pn=No%20Id"))
        assertNull(UpiQr.parse("upi://mandate?pa=a@b"))
        assertNull("two receivers", UpiQr.parse("upi://pay?pa=a@b&pa=c@d"))
    }

    @Test fun hidesDirectionTricksInNames() =
        assertEquals("abc", UpiQr.parse("upi://pay?pa=a@b&pn=a%E2%80%AEbc")!!.name)

    @Test fun everyWallpaperReadsBackExactly() {
        val art = Artwork(RuntimeEnvironment.getApplication())
        for (payload in listOf(plain, signed, "upi://pay?pa=a@b&pn=" + "Very Long Name ".repeat(12).trim().replace(" ", "%20")))
            for (look in Look.entries) for ((w, h) in listOf(1280 to 2856, 1080 to 2400, 720 to 1600, 720 to 1280)) {
                val picture = art.wallpaper(UpiQr.parse(payload)!!, look, w, h)
                assertEquals("$look $w x $h", listOf(payload), QrCodec.decode(picture))
            }
        assertEquals(listOf(signed), QrCodec.decode(art.sticker(UpiQr.parse(signed)!!)))
    }

    @Test fun readsSmallDarkAndLogoCoveredCodes() {
        assertEquals(listOf(plain), QrCodec.decode(screenshot(plain, 420, Color.WHITE, Color.BLACK, 0f)))
        assertEquals(listOf(plain), QrCodec.decode(screenshot(plain, 600, Color.rgb(18, 18, 24), Color.rgb(240, 240, 240), 0f)))
        assertEquals(listOf(plain), QrCodec.decode(screenshot(plain, 620, Color.WHITE, Color.rgb(95, 37, 159), 0.16f)))
    }

    @Test fun findsNothingInABlankPicture() =
        assertEquals(emptyList<String>(), QrCodec.decode(Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }))

    @Test fun storesAndRestores() {
        val app = RuntimeEnvironment.getApplication()
        QrStore(app).qr = UpiQr.parse(signed)
        assertNotNull(QrStore(app).qr)
        assertEquals(signed, QrStore(app).qr!!.payload)
    }

    private fun screenshot(payload: String, side: Int, back: Int, ink: Int, logo: Float): Bitmap {
        val grid = QrCodec.encode(payload)
        val cell = side / grid.size
        val bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(back)
        val paint = Paint().apply { color = ink; textSize = 48f }
        canvas.drawText("Test Driver", 360f, 400f, paint)
        for (y in 0 until grid.size) for (x in 0 until grid.size) if (grid[x, y])
            canvas.drawRect(300f + x * cell, 700f + y * cell, 300f + (x + 1) * cell, 700f + (y + 1) * cell, paint)
        if (logo > 0) {
            val middle = grid.size * cell / 2f
            canvas.drawCircle(300 + middle, 700 + middle, side * logo / 2, Paint().apply { color = Color.rgb(230, 60, 40) })
        }
        return bitmap
    }
}
