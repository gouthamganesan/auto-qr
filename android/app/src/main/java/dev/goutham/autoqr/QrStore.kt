package dev.goutham.autoqr

import android.content.Context
import androidx.core.content.edit

/** One QR, one look and one language, kept in the app's private storage and left out of backups. */
class QrStore(context: Context) {
    private val prefs = context.getSharedPreferences("qr", Context.MODE_PRIVATE)

    var qr: UpiQr?
        get() = prefs.getString("payload", null)?.let(UpiQr::parse)
        set(value) = prefs.edit { if (value == null) remove("payload") else putString("payload", value.payload) }

    /** What the driver has switched on, so a restart can put it back. */
    var floating: Boolean
        get() = prefs.getBoolean("floating", false)
        set(value) = prefs.edit { putBoolean("floating", value) }
    var onLockScreen: Boolean
        get() = prefs.getBoolean("lock", false)
        set(value) = prefs.edit { putBoolean("lock", value) }

    /** Which chat the floating QR is posted as. See [QrBubble]. */
    var chat: Int
        get() = prefs.getInt("chat", 0)
        set(value) = prefs.edit { putInt("chat", value) }

    var language: String?
        get() = prefs.getString("language", null)
        set(value) = prefs.edit { putString("language", value) }

    var look: Look
        get() = Look.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: Look.Marigold
        set(value) = prefs.edit { putString("look", value.name) }
}
