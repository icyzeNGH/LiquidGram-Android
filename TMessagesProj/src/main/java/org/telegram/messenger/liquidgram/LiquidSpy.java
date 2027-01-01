package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * "Shpion" (spy) module: keeps messages in chat when someone deletes them for everyone
 * (and when history is cleared remotely). Own deletions by the user are not affected.
 */
public final class LiquidSpy {

    private static int sessionSaved = 0;
    private static long lastToastMs = 0;
    private static final ArrayList<String> logLines = new ArrayList<>();

    private LiquidSpy() {
    }

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences("liquidgram_prefs", Context.MODE_PRIVATE) : null;
    }

    public static boolean isAntiDeleteEnabled() {
        try {
            SharedPreferences p = prefs();
            return p != null && p.getBoolean("spy_anti_delete", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setAntiDeleteEnabled(boolean enabled) {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putBoolean("spy_anti_delete", enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isNotifyEnabled() {
        try {
            SharedPreferences p = prefs();
            return p == null || p.getBoolean("spy_notify", true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setNotifyEnabled(boolean enabled) {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putBoolean("spy_notify", enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized int getSessionSaved() {
        return sessionSaved;
    }

    public static synchronized ArrayList<String> getLog() {
        return new ArrayList<>(logLines);
    }

    public static synchronized void clearLog() {
        logLines.clear();
        sessionSaved = 0;
    }

    public static void recordSaved(long dialogId, int count, ArrayList<Integer> ids) {
        if (count <= 0) return;
        final int total;
        String line;
        synchronized (LiquidSpy.class) {
            sessionSaved += count;
            total = sessionSaved;
            String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
            String where;
            if (dialogId > 0 && dialogId < Integer.MAX_VALUE) where = "личка/группа #" + dialogId;
            else if (dialogId < 0) where = "канал/чат #" + (-dialogId);
            else where = "чат";
            if (ids != null && ids.size() == 1) {
                line = time + " · " + where + " · сообщение #" + ids.get(0);
            } else {
                line = time + " · " + where + " · сохранено " + count + " шт.";
            }
            logLines.add(0, line);
            while (logLines.size() > 80) logLines.remove(logLines.size() - 1);
        }

        if (isNotifyEnabled()) {
            long now = System.currentTimeMillis();
            synchronized (LiquidSpy.class) {
                if (now - lastToastMs < 1500L) return;
                lastToastMs = now;
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    Context ctx = ApplicationLoader.applicationContext;
                    if (ctx != null) {
                        Toast.makeText(ctx, "Шпион: сохранено удалённых сообщений — " + total, Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable ignored) {
                }
            });
        }
    }
}
