package org.telegram.messenger.liquidgram;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileReader;

/** Plain framework Activity (no Telegram theme/glass dependencies) shown on startup crash. */
public class LgCrashActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        LgCrashGuard.inCrashActivity = true;
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawableResource(android.R.color.black);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(14, 18, 28));
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("LiquidGram — диагностика запуска");
        title.setTextColor(Color.rgb(182, 162, 255));
        title.setTextSize(18f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        String body = buildReport();
        TextView text = new TextView(this);
        text.setText(body);
        text.setTextColor(Color.rgb(235, 240, 250));
        text.setTextSize(12f);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp.setMargins(0, pad, 0, pad);
        root.addView(scroll, sp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button copy = new Button(this);
        copy.setText("Копировать");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("lg_crash", buildReport()));
            Toast.makeText(this, "Текст ошибки скопирован — пришли его в чат", Toast.LENGTH_LONG).show();
        });
        buttons.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));

        Button open = new Button(this);
        open.setText("Открыть снова");
        open.setOnClickListener(v -> {
            try {
                getSharedPreferences("lg_boot_guard", Context.MODE_PRIVATE).edit().putInt("boot_attempts", 0).apply();
                Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                }
            } catch (Throwable ignored) {
            }
            finish();
        });
        buttons.addView(open, new LinearLayout.LayoutParams(0, -2, 1f));

        root.addView(buttons);
        setContentView(root);

        try {
            File ext = getExternalFilesDir(null);
            if (ext != null) {
                java.io.FileOutputStream out = new java.io.FileOutputStream(new File(ext, "lg_crash_report.txt"), false);
                out.write(buildReport().getBytes("UTF-8"));
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private String buildReport() {
        String crash = readFile(new File(getFilesDir(), "lg_last_crash.txt"));
        String boot = LgCrashGuard.readBootLogTail();
        StringBuilder sb = new StringBuilder();
        if (crash != null && !crash.isEmpty()) {
            sb.append("ПОСЛЕДНЯЯ ОШИБКА:\n").append(crash).append("\n\n");
        } else {
            sb.append("Стектрейс не записан (возможен нативный краш или системное убийство). Ниже журнал этапов запуска — последняя строка показывает, где оборвалось:\n\n");
        }
        sb.append("BOOT LOG:\n").append(boot != null ? boot : "");
        return sb.toString();
    }

    private String readFile(File f) {
        try {
            if (!f.exists()) return null;
            FileReader r = new FileReader(f);
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
            r.close();
            return sb.toString();
        } catch (Throwable t) {
            return "read error: " + t;
        }
    }
}
