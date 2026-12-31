package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Diagnostic boot guard: records boot stages, catches uncaught Java exceptions and
 * displays the full stack trace in a separate process so it survives the main process death.
 * If the app dies before 15s of life 3 times in a row, safe mode disables glass/wallpapers for the session.
 */
public final class LgCrashGuard {

    private static final String PREFS = "lg_boot_guard";
    private static volatile Context appContext;
    private static volatile boolean installed = false;
    public static volatile boolean inCrashActivity = false;

    private LgCrashGuard() {
    }

    public static synchronized void init(Context ctx) {
        if (installed || ctx == null) return;
        installed = true;
        appContext = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;

        SharedPreferences p = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int attempts = p.getInt("boot_attempts", 0) + 1;
        p.edit().putInt("boot_attempts", attempts).commit();
        mark("=== process start, boot_attempts=" + attempts + " ===");

        if (attempts >= 3) {
            LiquidGramConfig.get().setRuntimeSafeMode(true);
            mark("SAFE MODE enabled after " + attempts + " early boots");
        }

        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                String trace = Log.getStackTraceString(e);
                String full = "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                        + "\nThread: " + t.getName() + " (id=" + t.getId() + ")\n\n" + trace + "\n\n=== BOOT LOG ===\n" + readBootLogTail();
                writeFile(new File(appContext.getFilesDir(), "lg_last_crash.txt"), full);
                mark("UNCAUGHT EXCEPTION on " + t.getName() + ": " + e);
            } catch (Throwable ignored) {
            }

            if (inCrashActivity) {
                if (prev != null) prev.uncaughtException(t, e);
                return;
            }

            try {
                Intent i = new Intent();
                i.setClassName(appContext.getPackageName(), "org.telegram.messenger.liquidgram.LgCrashActivity");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                i.putExtra("show_crash", true);
                appContext.startActivity(i);
            } catch (Throwable ex) {
                Log.e("LgCrashGuard", "failed to start crash activity", ex);
            }
            try {
                Thread.sleep(900);
            } catch (Throwable ignored) {
            }
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(10);
        });

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("boot_attempts", 0).commit();
                mark("boot survived 15s — boot_attempts reset to 0");
            } catch (Throwable ignored) {
            }
        }, 15000L);
    }

    public static void mark(String msg) {
        try {
            Context c = appContext;
            String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()) + " [" + android.os.Process.myPid() + "] " + msg + "\n";
            File f = new File(c != null ? c.getFilesDir() : new File("/data/local/tmp"), "lg_boot.log");
            if (f.length() > 131072) {
                writeFile(f, "log truncated\n" + line);
            } else {
                appendFile(f, line);
            }
        } catch (Throwable ignored) {
        }
    }

    public static String readBootLogTail() {
        try {
            File f = new File(appContext.getFilesDir(), "lg_boot.log");
            if (!f.exists()) return "(no boot log)";
            long len = f.length();
            FileReader r = new FileReader(f);
            if (len > 16384) r.skip(len - 16384);
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[2048];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
            r.close();
            return sb.toString();
        } catch (Throwable t) {
            return "err reading log: " + t;
        }
    }

    private static synchronized void writeFile(File f, String content) throws Exception {
        FileOutputStream out = new FileOutputStream(f, false);
        out.write(content.getBytes("UTF-8"));
        out.close();
    }

    private static synchronized void appendFile(File f, String content) throws Exception {
        FileOutputStream out = new FileOutputStream(f, true);
        out.write(content.getBytes("UTF-8"));
        out.close();
    }
}
