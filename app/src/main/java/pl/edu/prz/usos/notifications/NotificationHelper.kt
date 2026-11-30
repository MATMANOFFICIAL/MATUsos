package pl.edu.prz.usos.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import pl.edu.prz.usos.MainActivity
import pl.edu.prz.usos.R

object NotificationHelper {

    private const val CHANNEL_UPDATES = "matusos_updates"
    private const val CHANNEL_STATUS = "matusos_status"

    private const val ID_GRADES = 1001
    private const val ID_TESTS = 1002
    private const val ID_SCHEDULE = 1003
    private const val ID_USOS_DOWN = 1004
    private const val ID_USOS_UP = 1005

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            "Zmiany w USOS (oceny, plan, sprawdziany)",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Powiadomienia o nowych ocenach, sprawdzianach i zmianach w planie zajęć."
        }
        val status = NotificationChannel(
            CHANNEL_STATUS,
            "Status serwera USOS PRz",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Powiadomienia o awarii i powrocie działania serwerów USOS PRz."
        }
        manager.createNotificationChannel(updates)
        manager.createNotificationChannel(status)
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewGrades(context: Context, title: String, body: String) {
        send(context, CHANNEL_UPDATES, ID_GRADES, title, body)
    }

    fun notifyNewTests(context: Context, title: String, body: String) {
        send(context, CHANNEL_UPDATES, ID_TESTS, title, body)
    }

    fun notifyScheduleChanged(context: Context, title: String, body: String) {
        send(context, CHANNEL_UPDATES, ID_SCHEDULE, title, body)
    }

    fun notifyUsosDown(context: Context) {
        send(
            context,
            CHANNEL_STATUS,
            ID_USOS_DOWN,
            "USOS PRz nie odpowiada",
            "Masz połączenie z internetem, ale serwer USOS PRz chwilowo nie odpowiada. Korzystasz z kopii lokalnej."
        )
    }

    fun notifyUsosUp(context: Context) {
        send(
            context,
            CHANNEL_STATUS,
            ID_USOS_UP,
            "USOS PRz znów działa",
            "Połączenie z serwerem USOS PRz zostało przywrócone."
        )
    }

    private fun send(context: Context, channelId: String, notificationId: Int, title: String, body: String) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
