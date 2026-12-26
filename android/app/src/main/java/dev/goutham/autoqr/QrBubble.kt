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
class QrBubble(base: Context) {
    private val context = Languages.wrap(base)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val store = QrStore(context)

    /** Bubbles need Android 11, and Android turns them off on low-memory phones. */
    val supported: Boolean
        get() = Build.VERSION.SDK_INT >= 30 && !context.getSystemService(ActivityManager::class.java).isLowRamDevice

    val mayNotify: Boolean
        get() = (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            manager.areNotificationsEnabled()

    /** True until the driver has let this app float anything at all. */
    val blocked: Boolean
        get() = Build.VERSION.SDK_INT >= 31 && manager.bubblePreference == NotificationManager.BUBBLE_PREFERENCE_NONE

    private val posted get() = manager.activeNotifications.firstOrNull { it.id == ID }
    val floating: Boolean get() = posted?.let { it.notification.flags and Notification.FLAG_BUBBLE != 0 } ?: false

    fun show() {
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.channel_float), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
            setAllowBubbles(true)
        }
        manager.createNotificationChannel(channel)

        val chat = chat()
        val icon = IconCompat.createWithResource(context, R.mipmap.bubble_face)
        val me = Person.Builder().setName("My QR").setIcon(icon).setKey(chat).setImportant(true).build()
        val open = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        ShortcutManagerCompat.pushDynamicShortcut(
            context,
            ShortcutInfoCompat.Builder(context, chat)
                .setShortLabel("My QR").setLongLived(true).setPerson(me).setIcon(icon)
                .setLocusId(LocusIdCompat(chat)).setIntent(open).build(),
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
            .setShortcutId(chat)
            .setLocusId(LocusIdCompat(chat))
            .addPerson(me)
            .setStyle(NotificationCompat.MessagingStyle(Person.Builder().setName("You").build()).addMessage(context.getString(R.string.tap_to_show), System.currentTimeMillis(), me))
            .setBubbleMetadata(NotificationCompat.BubbleMetadata.Builder(bubble, icon).setDesiredHeight(560).setSuppressNotification(true).setDeleteIntent(RestartReceiver.forgetFloating(context)).build())
            .setOnlyAlertOnce(true)
            .setDeleteIntent(RestartReceiver.forgetFloating(context))
            .setShowWhen(false)
            .build()
        if (mayNotify) manager.notify(ID, notification)
    }

    /**
     * "Don't bubble conversation" sits next to "Dismiss" in Android's own menu and sticks to that chat for good.
     * Tapping the button afterwards is a clear yes, so the QR moves to a fresh chat.
     */
    private fun chat(): String {
        val current = "my_qr_${store.chat}"
        if (Build.VERSION.SDK_INT < 30) return current
        val refused = manager.getNotificationChannel(CHANNEL, current)?.let { it.conversationId == current && !it.canBubble() } ?: false
        if (!refused) return current
        ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(current))
        store.chat++
        return "my_qr_${store.chat}"
    }

    /** A bubble that was dragged away only comes back if the old notification is gone first. */
    fun clear() = manager.cancel(ID)

    fun settings(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private companion object {
        const val ID = 7
        const val CHANNEL = "floating_qr"
    }
}
