package app.skinjournal;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Shows routine and check-in reminders, and reschedules them after reboots or time changes. */
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "routine";

    @Override
    public void onReceive(Context c, Intent intent) {
        String slot = intent.getStringExtra("slot");
        String action = intent.getAction();
        if (slot != null && action == null) {
            show(c, slot);
        } else if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return;
        }
        Reminders.scheduleAll(c);
    }

    private void show(Context c, String slot) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Routine reminders",
                NotificationManager.IMPORTANCE_DEFAULT));

        String title, text, hash;
        int id;
        switch (slot) {
            case "am":
                title = "Morning routine";
                text = "Cleanse, treat, moisturize, and finish with sunscreen.";
                hash = "today";
                id = 1;
                break;
            case "pm":
                title = "Evening routine";
                text = "Time to take the day off your skin.";
                hash = "today";
                id = 2;
                break;
            default:
                title = "Weekly check-in";
                text = "Rate your skin and take this week's progress photo.";
                hash = "progress";
                id = 3;
        }
        Intent open = new Intent(c, MainActivity.class)
                .putExtra("hash", hash)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(c.getColor(R.color.plum))
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(id, n);
    }
}
