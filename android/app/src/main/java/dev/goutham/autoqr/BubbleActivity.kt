package dev.goutham.autoqr

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** What opens from the floating button: the code, who it pays, and nothing to tap by mistake. */
open class BubbleActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Languages.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        val qr = QrStore(this).qr
        setContent {
            AutoQrTheme {
                // White in dark mode too: this is a code to scan, not a page to read.
                Column(
                    Modifier.fillMaxSize().background(Color.White).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    if (qr == null) Text(stringResource(R.string.empty_bubble), color = Ink, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    else {
                        QrImage(qr, Modifier.weight(1f, fill = false))
                        Text(qr.name.ifEmpty { qr.id }, color = Ink, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        if (qr.name.isNotEmpty()) Text(qr.id, color = Color(0xFF5C5848), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * The same page opened from the notification. It shows over a locked phone, so a driver with a covered
 * wallpaper is still one tap away. A payment QR is made to be shown to strangers, and nothing else is reachable from it.
 */
class LockedQrActivity : BubbleActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setShowWhenLocked(true)
        super.onCreate(savedInstanceState)
    }
}
