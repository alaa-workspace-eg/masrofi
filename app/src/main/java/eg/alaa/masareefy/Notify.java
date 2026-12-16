package eg.alaa.masareefy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * The app's own notifications: one channel, and three things that can arrive on it. None of them
 * carries an amount, a sender or a merchant, so a notification on a locked screen says nothing
 * about his money. A refused permission is not an error: every notification here has a screen
 * behind it that shows the same thing when he next opens the app.
 */
final class Notify {

    static final String CHANNEL = "masrofi";
    static final int ID_REMINDER = 4101;
    static final int ID_INVENTORY = 4102;
    static final int ID_UNREADABLE = 4103;
    static final int ID_ROSCA = 4104;

    private Notify() {
    }

    /** True when a notification would actually be shown. Below Android 13 there is no runtime ask. */
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT < 33) {
            return true;
        }
        return c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED;
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CHANNEL,
                c.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription(c.getString(R.string.notify_channel_desc));
        ch.setShowBadge(true);
        nm.createNotificationChannel(ch);
    }

    /** Posts one notification, or does nothing when he has not allowed them. */
    static void post(Context c, int id, String title, String body, Class<?> open) {
        if (!allowed(c)) {
            return;
        }
        channel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Intent i = new Intent(c, open);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(c, id, i, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_money)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true);
        nm.notify(id, b.build());
    }

    static void cancel(Context c, int id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(id);
        }
    }
}
