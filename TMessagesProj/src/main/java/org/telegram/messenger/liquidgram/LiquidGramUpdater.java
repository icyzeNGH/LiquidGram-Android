package org.telegram.messenger.liquidgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.LayoutHelper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Automatic + manual GitHub Releases updater for LiquidGram Android.
 * Repo: icyzeNGH/LiquidGram-Android. Expects assets named e.g. LiquidGram-0.7.7-android-arm64.apk.
 */
public class LiquidGramUpdater {

    public static final String REPO = "icyzeNGH/LiquidGram-Android";
    private static final String RELEASES_WEB = "https://github.com/" + REPO + "/releases";
    private static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String API_LIST = "https://api.github.com/repos/" + REPO + "/releases?per_page=10";
    private static final String UA = "LiquidGram-Android/" + BuildConfig.VERSION_NAME;
    private static final long AUTO_CHECK_MIN_INTERVAL_MS = 4L * 60L * 60L * 1000L; // 4 hours

    private static volatile boolean autoCheckedThisProcess = false;
    private static volatile boolean downloadInProgress = false;

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoaderHolder.ctx();
        return ctx != null ? ctx.getSharedPreferences("liquidgram_prefs", Context.MODE_PRIVATE) : null;
    }

    private static class ApplicationLoaderHolder {
        static Context ctx() {
            return org.telegram.messenger.ApplicationLoader.applicationContext;
        }
    }

    public static boolean isAutoCheckEnabled() {
        try {
            SharedPreferences p = prefs();
            return p == null || p.getBoolean("auto_check_updates", true);
        } catch (Throwable e) {
            return true;
        }
    }

    public static void setAutoCheckEnabled(boolean value) {
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().putBoolean("auto_check_updates", value).apply();
        }
    }

    public static boolean isAutoDownloadEnabled() {
        try {
            SharedPreferences p = prefs();
            return p == null || p.getBoolean("auto_download_updates", true);
        } catch (Throwable e) {
            return true;
        }
    }

    public static void setAutoDownloadEnabled(boolean value) {
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().putBoolean("auto_download_updates", value).apply();
        }
    }

    /** Hooked from LaunchActivity.checkAppUpdate. manual=true when user explicitly pressed check. */
    public static void checkFromLaunch(Activity activity, boolean manual) {
        if (!manual) {
            if (!isAutoCheckEnabled() || autoCheckedThisProcess) {
                return;
            }
            SharedPreferences p = prefs();
            long now = System.currentTimeMillis();
            if (p != null && now - p.getLong("last_auto_update_check", 0L) < AUTO_CHECK_MIN_INTERVAL_MS) {
                return;
            }
            autoCheckedThisProcess = true;
            if (p != null) {
                p.edit().putLong("last_auto_update_check", now).apply();
            }
            // Small delay so the main UI finishes opening first.
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                    () -> runCheck(activity, false), 7000);
            return;
        }
        runCheck(activity, true);
    }

    /** Entry from our own settings button. */
    public static void checkForUpdate(Activity activity, boolean manual) {
        runCheck(activity, manual);
    }

    private static void runCheck(Activity activity, boolean manual) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        new Thread(() -> {
            try {
                JSONObject release = fetchRelease();
                if (release == null) {
                    throw new Exception("Релизы ещё не опубликованы в " + REPO);
                }
                String tag = release.optString("tag_name", "0.0.0");
                String remoteVersion = tag.startsWith("v") ? tag.substring(1) : tag;
                String apkUrl = null;
                String apkName = null;
                long apkSize = 0;
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    JSONObject chosen = null;
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        if (!name.toLowerCase().endsWith(".apk")) continue;
                        if (chosen == null) chosen = a;
                        if (name.contains("arm64")) {
                            chosen = a;
                            break;
                        }
                    }
                    if (chosen != null) {
                        apkUrl = chosen.optString("browser_download_url", null);
                        apkName = chosen.optString("name", "LiquidGram-update.apk");
                        apkSize = chosen.optLong("size", 0);
                    }
                }
                final String fApkUrl = apkUrl;
                final String fApkName = apkName;
                final long fApkSize = apkSize;
                final String notes = release.optString("body", "");
                AndroidUtilities.runOnUIThread(() -> {
                    if (activity.isFinishing()) {
                        return;
                    }
                    if (compareVersions(remoteVersion, BuildConfig.VERSION_NAME) > 0) {
                        onUpdateFound(activity, remoteVersion, notes, fApkUrl, fApkName, fApkSize, manual);
                    } else {
                        clearDownloadedPrefs();
                        cleanupOldApks();
                        if (manual) {
                            toastOrDialog(activity, "У вас последняя версия LiquidGram (" + BuildConfig.VERSION_NAME + ")");
                        }
                    }
                });
            } catch (Throwable e) {
                FileLog.e("LiquidGram: update check failed", e);
                if (manual) {
                    AndroidUtilities.runOnUIThread(() -> toastOrDialog(activity, "Не удалось проверить обновления: " + e.getMessage()));
                }
            }
        }).start();
    }

    private static void onUpdateFound(Activity activity, String version, String notes,
                                      String apkUrl, String apkName, long apkSize, boolean manual) {
        if (apkUrl == null || apkUrl.isEmpty()) {
            if (manual) {
                showBrowserFallback(activity, version);
            }
            return;
        }
        if (manual) {
            String sizeText = apkSize > 0 ? String.format(" (%.1f МБ)", apkSize / 1024.0 / 1024.0) : "";
            String body = notes == null || notes.trim().isEmpty() ? "Доступно обновление LiquidGram." : notes.trim();
            if (body.length() > 1100) body = body.substring(0, 1100) + "…";
            final String fn = apkName;
            new AlertDialog.Builder(activity)
                    .setTitle("LiquidGram " + version)
                    .setMessage(body + "\n\nФайл: " + fn + sizeText)
                    .setPositiveButton("Скачать и установить", (d, w) -> startDownload(activity, version, apkUrl, fn, false))
                    .setNegativeButton("Позже", null)
                    .show();
            return;
        }

        // Automatic flow: don't nag for a version user skipped, unless already downloaded and ready.
        SharedPreferences p = prefs();
        File already = getReadyDownload(version);
        if (already != null && already.exists()) {
            showReadyInstallDialog(activity, version, already, true);
            return;
        }
        String skipped = p != null ? p.getString("auto_skipped_version", "") : "";
        if (version.equals(skipped)) {
            return;
        }

        if (isAutoDownloadEnabled()) {
            if (!downloadInProgress) {
                toast(activity, "Скачивается обновление LiquidGram " + version + "…");
                startDownload(activity, version, apkUrl, apkName, true);
            }
        } else {
            new AlertDialog.Builder(activity)
                    .setTitle("Доступна LiquidGram " + version)
                    .setMessage("Вышла новая версия. Скачать обновление?")
                    .setPositiveButton("Скачать", (d, w) -> startDownload(activity, version, apkUrl, apkName, false))
                    .setNegativeButton("Позже", (d, w) -> {
                        SharedPreferences pp = prefs();
                        if (pp != null) pp.edit().putString("auto_skipped_version", version).apply();
                    })
                    .show();
        }
    }

    private static File getReadyDownload(String version) {
        SharedPreferences p = prefs();
        if (p == null) return null;
        String dv = p.getString("auto_downloaded_version", "");
        String path = p.getString("auto_downloaded_path", "");
        if (version.equals(dv) && !path.isEmpty()) {
            File f = new File(path);
            if (f.exists() && f.length() > 10_000_000) return f;
        }
        return null;
    }

    private static void saveReadyDownload(String version, String path) {
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().putString("auto_downloaded_version", version)
                    .putString("auto_downloaded_path", path)
                    .remove("auto_skipped_version")
                    .apply();
        }
    }

    private static void clearDownloadedPrefs() {
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().remove("auto_downloaded_version").remove("auto_downloaded_path").apply();
        }
    }

    private static void showReadyInstallDialog(Activity activity, String version, File apk, boolean auto) {
        new AlertDialog.Builder(activity)
                .setTitle("Обновление LiquidGram " + version + " скачано")
                .setMessage("APK уже загружен. Нажмите «Установить» и подтвердите установку в системном окне Android.")
                .setPositiveButton("Установить", (d, w) -> installApk(activity, apk))
                .setNegativeButton("Позже", (d, w) -> {
                    if (auto) {
                        SharedPreferences p = prefs();
                        if (p != null) p.edit().putString("auto_skipped_version", version).apply();
                    }
                })
                .show();
    }

    private static void showBrowserFallback(Activity activity, String version) {
        new AlertDialog.Builder(activity)
                .setTitle("LiquidGram " + version)
                .setMessage("На странице релиза нет Android APK. Открыть релизы в браузере?")
                .setPositiveButton("Открыть", (d, w) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_WEB)));
                    } catch (Throwable ignored) {
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static void startDownload(Activity activity, String version, String url, String fileName, boolean silentAuto) {
        downloadInProgress = true;
        final boolean[] cancelled = {false};
        final AlertDialog[] progressDialogHolder = new AlertDialog[1];
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        if (!silentAuto) {
            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = AndroidUtilities.dp(20);
            box.setPadding(pad, pad / 2, pad, 0);
            box.addView(bar, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            progressDialogHolder[0] = new AlertDialog.Builder(activity)
                    .setTitle("Загрузка LiquidGram " + version)
                    .setView(box)
                    .setNegativeButton("Отмена", (d, w) -> cancelled[0] = true)
                    .setOnCancelListener(d -> cancelled[0] = true)
                    .show();
        }

        final String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) dir = new File(activity.getFilesDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                final File outFile = new File(dir, safeName);
                File partFile = new File(dir, safeName + ".part");
                conn = open(url, "application/octet-stream");
                conn.setReadTimeout(60000);
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                long total = conn.getContentLengthLong();
                InputStream in = conn.getInputStream();
                OutputStream out = new FileOutputStream(partFile);
                byte[] buf = new byte[65536];
                long written = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    if (cancelled[0]) break;
                    out.write(buf, 0, n);
                    written += n;
                    if (!silentAuto && total > 0) {
                        final int p = (int) (written * 1000L / total);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (progressDialogHolder[0] != null && progressDialogHolder[0].isShowing()) {
                                bar.setProgress(p);
                            }
                        });
                    }
                }
                out.flush();
                out.close();
                in.close();
                if (cancelled[0]) {
                    partFile.delete();
                    return;
                }
                if (outFile.exists()) outFile.delete();
                if (!partFile.renameTo(outFile)) {
                    throw new Exception("Не удалось сохранить файл APK");
                }
                saveReadyDownload(version, outFile.getAbsolutePath());
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuiet(progressDialogHolder[0]);
                    showReadyInstallDialog(activity, version, outFile, silentAuto);
                });
            } catch (Throwable e) {
                FileLog.e("LiquidGram: download failed", e);
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuiet(progressDialogHolder[0]);
                    if (!cancelled[0]) {
                        toastOrDialog(activity, "Не удалось скачать обновление: " + e.getMessage());
                    }
                });
            } finally {
                downloadInProgress = false;
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static void dismissQuiet(AlertDialog d) {
        if (d != null) {
            try {
                d.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void installApk(Activity activity, File apk) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
                new AlertDialog.Builder(activity)
                        .setTitle("Разрешите установку")
                        .setMessage("Разрешите установку приложений из LiquidGram в настройках Android, затем нажмите «Установить» ещё раз.")
                        .setPositiveButton("Открыть настройки", (d, w) -> {
                            try {
                                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + activity.getPackageName())));
                            } catch (Throwable ignored) {
                            }
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                return;
            }
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Throwable e) {
            FileLog.e("LiquidGram: install intent failed", e);
            toastOrDialog(activity, "Ошибка запуска установщика: " + e.getMessage());
        }
    }

    private static JSONObject fetchRelease() throws Exception {
        HttpURLConnection conn = open(API_LATEST, "application/vnd.github+json");
        try {
            if (conn.getResponseCode() == 200) {
                return new JSONObject(readAll(conn.getInputStream()));
            }
        } finally {
            conn.disconnect();
        }
        HttpURLConnection list = open(API_LIST, "application/vnd.github+json");
        try {
            if (list.getResponseCode() != 200) throw new Exception("GitHub API: HTTP " + list.getResponseCode());
            JSONArray arr = new JSONArray(readAll(list.getInputStream()));
            JSONObject firstPre = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null || r.optBoolean("draft", false)) continue;
                if (!r.optBoolean("prerelease", false)) return r;
                if (firstPre == null) firstPre = r;
            }
            return firstPre;
        } finally {
            list.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String accept) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", UA);
        if (accept != null) conn.setRequestProperty("Accept", accept);
        return conn;
    }

    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line).append('\n');
            if (sb.length() > 4_000_000) break;
        }
        return sb.toString();
    }

    private static int compareVersions(String a, String b) {
        try {
            String[] pa = a.replaceAll("[^0-9.].*$", "").split("\\.");
            String[] pb = b.replaceAll("[^0-9.].*$", "").split("\\.");
            for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
                int va = i < pa.length && !pa[i].isEmpty() ? Integer.parseInt(pa[i]) : 0;
                int vb = i < pb.length && !pb[i].isEmpty() ? Integer.parseInt(pb[i]) : 0;
                if (va != vb) return Integer.compare(va, vb);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void cleanupOldApks() {
        try {
            Context ctx = ApplicationLoaderHolder.ctx();
            if (ctx == null) return;
            File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir == null) return;
            File[] files = dir.listFiles();
            if (files == null) return;
            String keepName = "LiquidGram-" + BuildConfig.VERSION_NAME;
            for (File f : files) {
                if (f.getName().endsWith(".apk") && !f.getName().contains(keepName)) {
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void toast(Activity activity, String msg) {
        android.widget.Toast.makeText(activity, msg, android.widget.Toast.LENGTH_LONG).show();
    }

    private static void toastOrDialog(Activity activity, String msg) {
        if (activity.isFinishing()) return;
        try {
            new AlertDialog.Builder(activity).setTitle("LiquidGram").setMessage(msg).setPositiveButton("OK", null).show();
        } catch (Throwable e) {
            toast(activity, msg);
        }
    }
}
