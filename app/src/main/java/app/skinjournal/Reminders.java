package app.skinjournal;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.Calendar;

/** Stores the reminder times the page sends and schedules them with AlarmManager. */
final class Reminders {
    static final String[] SLOTS = {"am", "pm", "check"};
    private static final long WINDOW_MS = 10 * 60 * 1000L;

    private Reminders() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    static void save(Context c, String json) {
        prefs(c).edit().putString("json", json == null ? "{}" : json).apply();
    }

    private static JSONObject read(Context c) {
        try {
            return new JSONObject(prefs(c).getString("json", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static boolean anyOn(Context c) {
        for (String s : SLOTS) if (next(read(c), s) > 0) return true;
        return false;
    }

    static void scheduleAll(Context c) {
        JSONObject o = read(c);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        for (int i = 0; i < SLOTS.length; i++) {
            PendingIntent pi = intent(c, SLOTS[i], i);
            long at = next(o, SLOTS[i]);
            am.cancel(pi);
            if (at > 0) am.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pi);
        }
    }

    private static PendingIntent intent(Context c, String slot, int code) {
        Intent i = new Intent(c, ReminderReceiver.class).putExtra("slot", slot);
        return PendingIntent.getBroadcast(c, 100 + code, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Next time this reminder fires, in ms, or 0 if it is off. */
    static long next(JSONObject o, String slot) {
        String time = o.optString("check".equals(slot) ? "ct" : slot, "");
        if (!time.matches("\\d\\d:\\d\\d")) return 0;
        int h = Integer.parseInt(time.substring(0, 2));
        int m = Integer.parseInt(time.substring(3, 5));
        if (h > 23 || m > 59) return 0;
        int weekday = -1;
        if ("check".equals(slot)) {
            String d = o.optString("day", "");
            if (!d.matches("[0-6]")) return 0;
            weekday = Integer.parseInt(d) + 1; // JS Sunday=0, Calendar.SUNDAY=1
        }
        Calendar now = Calendar.getInstance();
        Calendar t = (Calendar) now.clone();
        t.set(Calendar.HOUR_OF_DAY, h);
        t.set(Calendar.MINUTE, m);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            if (t.after(now) && (weekday < 0 || t.get(Calendar.DAY_OF_WEEK) == weekday)) break;
            t.add(Calendar.DAY_OF_YEAR, 1);
        }
        return t.getTimeInMillis();
    }
}
