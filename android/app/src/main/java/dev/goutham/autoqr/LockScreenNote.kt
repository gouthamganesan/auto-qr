package dev.goutham.autoqr

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * A quiet notification that rides along with the lock-screen picture, for two reasons found by testing:
 * stock Android draws a giant clock over the QR when there are no notifications at all, and other apps'
 * notifications can cover the QR. This keeps the clock small, and tapping it opens the QR without unlocking.
 */
class LockScreenNote(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show() {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Lock screen QR", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Opens your QR from the lock screen"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(context, 2, Intent(context, LockedQrActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_qr)
            .setContentTitle("Tap to show your QR")
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // From Android 14 an ongoing note survives "Clear all" but can still be swiped away. Before that it can't.
            .setOngoing(Build.VERSION.SDK_INT >= 34)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .build()
        if (QrBubble(context).mayNotify) manager.notify(ID, note)
    }

    private companion object {
        const val ID = 8
        const val CHANNEL = "lock_screen_qr"
    }
}

/** Notifications don't survive a restart, so put back whatever was on. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val store = QrStore(context)
        if (store.qr == null) return
        if (store.onLockScreen) LockScreenNote(context).show()
        if (store.floating) QrBubble(context).show()
    }
}
