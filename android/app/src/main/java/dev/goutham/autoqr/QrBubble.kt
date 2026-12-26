package dev.goutham.autoqr

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * The floating QR. Android only floats conversations, so the QR is posted as a chat with "My QR":
 * a long-lived shortcut, a person and a message, with [BubbleActivity] inside.
 */
class QrBubble(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Bubbles need Android 11, and Android turns them off on low-memory phones. */
    val supported: Boolean
        get() = Build.VERSION.SDK_INT >= 30 && !context.getSystemService(ActivityManager::class.java).isLowRamDevice

    val mayNotify: Boolean
        get() = (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            manager.areNotificationsEnabled()

    /** True once the driver has picked "All conversations can bubble". Until then Android keeps it a plain notification. */
    val allowed: Boolean
        get() = Build.VERSION.SDK_INT >= 31 && manager.bubblePreference == NotificationManager.BUBBLE_PREFERENCE_ALL

    private val posted get() = manager.activeNotifications.firstOrNull { it.id == ID }
    val on: Boolean get() = posted != null
    val floating: Boolean get() = posted?.let { it.notification.flags and Notification.FLAG_BUBBLE != 0 } ?: false

    fun show() {
        val channel = NotificationChannel(CHANNEL, "Floating QR", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Keeps your QR floating over other apps"
            setSound(null, null)
            enableVibration(false)
            setAllowBubbles(true)
        }
        manager.createNotificationChannel(channel)

        val icon = IconCompat.createWithResource(context, R.mipmap.bubble_face)
        val me = Person.Builder().setName("My QR").setIcon(icon).setKey(SHORTCUT).setImportant(true).build()
        val open = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        ShortcutManagerCompat.pushDynamicShortcut(
            context,
            ShortcutInfoCompat.Builder(context, SHORTCUT)
                .setShortLabel("My QR").setLongLived(true).setPerson(me).setIcon(icon)
                .setLocusId(LocusIdCompat(SHORTCUT)).setIntent(open).build(),
        )

        // Bubbles insist on a mutable intent. It names our own unexported activity, so nothing else can redirect it.
        val bubble = PendingIntent.getActivity(
            context, 0, Intent(context, BubbleActivity::class.java).setAction(Intent.ACTION_VIEW),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        val tap = PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_qr)
            .setContentTitle("My QR")
            .setContentIntent(tap)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setShortcutId(SHORTCUT)
            .setLocusId(LocusIdCompat(SHORTCUT))
            .addPerson(me)
            .setStyle(NotificationCompat.MessagingStyle(Person.Builder().setName("You").build()).addMessage("Tap to show your QR", System.currentTimeMillis(), me))
            .setBubbleMetadata(NotificationCompat.BubbleMetadata.Builder(bubble, icon).setDesiredHeight(560).setSuppressNotification(true).build())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()
        if (mayNotify) manager.notify(ID, notification)
    }

    fun hide() = manager.cancel(ID)

    fun settings(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private companion object {
        const val ID = 7
        const val CHANNEL = "floating_qr"
        const val SHORTCUT = "my_qr"
    }
}
