package dev.goutham.autoqr

import android.app.Application
import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.view.WindowManager
import android.os.Build
import android.util.DisplayMetrics
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max

sealed interface Screen {
    data object Language : Screen
    data object Start : Screen
    data class Confirm(val qr: UpiQr) : Screen
    data class Ready(val qr: UpiQr) : Screen
}

class QrViewModel(app: Application) : AndroidViewModel(app) {
    private val store = QrStore(app)
    private val art = Artwork(app)

    var screen by mutableStateOf<Screen>(if (store.language == null) Screen.Language else home()); private set
    var look by mutableStateOf(store.look); private set
    var previews by mutableStateOf<Map<Look, Bitmap>>(emptyMap()); private set
    @get:StringRes var problem by mutableStateOf<Int?>(null); private set
    var busy by mutableStateOf(false); private set
    @get:StringRes var message by mutableStateOf<Int?>(null)

    /** Set once the first slide has been read, so a failed picture comes back to the second. */
    var sawProblem by mutableStateOf(false)
    val language get() = store.language

    val screenSize: Pair<Int, Int> = run {
        val windows = app.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= 30) windows.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        else DisplayMetrics().also { @Suppress("DEPRECATION") windows.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        minOf(w, h) to max(w, h)
    }

    init { store.qr?.let(::draw) }

    private fun home(): Screen = store.qr?.let { Screen.Ready(it) } ?: Screen.Start

    fun chooseLanguage() { screen = Screen.Language }
    fun speak(language: Language) { store.language = language.tag; screen = home() }

    fun read(uri: Uri) = work {
        problem = null
        val texts = try { withContext(Dispatchers.Default) { QrCodec.decode(load(uri)) } } catch (_: IOException) {
            problem = R.string.error_open; screen = Screen.Start; return@work
        } catch (_: SecurityException) {
            problem = R.string.error_open; screen = Screen.Start; return@work
        }
        val codes = texts.mapNotNull(UpiQr::parse)
        if (codes.size != 1) screen = Screen.Start
        when {
            texts.isEmpty() -> problem = R.string.error_none
            codes.isEmpty() -> problem = R.string.error_not_upi
            codes.size > 1 -> problem = R.string.error_many
            else -> screen = Screen.Confirm(codes.single())
        }
    }

    fun confirm(qr: UpiQr) = work {
        // Read the finished picture back. If it doesn't say exactly what the original said, it isn't offered.
        val (w, h) = screenSize
        val faithful = withContext(Dispatchers.Default) { Look.entries.all { QrCodec.decode(art.wallpaper(qr, it, w, h)) == listOf(qr.payload) } }
        if (!faithful) {
            problem = R.string.error_copy
            screen = Screen.Start
            return@work
        }
        store.qr = qr
        screen = Screen.Ready(qr)
        draw(qr)
    }

    fun choose(next: Look) {
        look = next
        store.look = next
    }

    /** Back to the start. The saved QR stays until a new one is confirmed. */
    fun startOver() { problem = null; screen = Screen.Start }
    fun cancelChange() { problem = null; screen = home() }
    val hasSaved get() = store.qr != null

    fun setLockScreen(qr: UpiQr) = work {
        message = try {
            withContext(Dispatchers.IO) {
                val (w, h) = screenSize
                val walls = WallpaperManager.getInstance(getApplication())
                if (!walls.isWallpaperSupported || !walls.isSetWallpaperAllowed) null
                else walls.setBitmap(art.wallpaper(qr, look, w, h), null, false, WallpaperManager.FLAG_LOCK).takeIf { it != 0 }
            }?.let {
                store.onLockScreen = true
                LockScreenNote(getApplication()).show()
                R.string.lock_done
            } ?: R.string.lock_refused
        } catch (_: IOException) { R.string.lock_refused }
    }

    fun save(qr: UpiQr) = work {
        message = try {
            withContext(Dispatchers.IO) {
                val (w, h) = screenSize
                val files = getApplication<Application>().contentResolver
                val uri = files.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "My QR ${look.name}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/My QR")
                }) ?: throw IOException("no uri")
                files.openOutputStream(uri)?.use { art.wallpaper(qr, look, w, h).compress(Bitmap.CompressFormat.PNG, 100, it) } ?: throw IOException("no stream")
            }
            R.string.saved
        } catch (_: IOException) { R.string.save_failed }
    }

    fun share(qr: UpiQr, send: (Intent) -> Unit) = work {
        val app = getApplication<Application>()
        val uri = try {
            withContext(Dispatchers.IO) {
                val (w, h) = screenSize
                val file = File(app.cacheDir, "shared").apply { mkdirs() }.resolve("my-qr.png")
                file.outputStream().use { art.wallpaper(qr, look, w, h).compress(Bitmap.CompressFormat.PNG, 100, it) }
                FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            }
        } catch (_: IOException) { message = R.string.save_failed; return@work }
        val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = android.content.ClipData.newRawUri(null, uri)
        send(Intent.createChooser(intent, null))
    }

    suspend fun sticker(qr: UpiQr): Bitmap = withContext(Dispatchers.Default) { art.sticker(qr) }

    /** Half size is plenty on screen. The real picture is drawn at full size when it's used. */
    private fun draw(qr: UpiQr) {
        previews = emptyMap()
        viewModelScope.launch {
            val (w, h) = screenSize
            previews = withContext(Dispatchers.Default) { Look.entries.associateWith { art.wallpaper(qr, it, w / 2, h / 2) } }
        }
    }

    private fun load(uri: Uri): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getApplication<Application>().contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(max(1, max(info.size.width, info.size.height) / 3000))
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch { try { block() } catch (e: CancellationException) { throw e } finally { busy = false } }
    }
}
