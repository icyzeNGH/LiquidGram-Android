package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;

/**
 * Adapts interface accent and outgoing bubble colors to the current live wallpaper palette.
 * On dark wallpapers colors become brighter; on bright wallpapers they become deeper/darker.
 */
public final class LiquidThemeAdapter {

    private static final String PREFS = "liquidgram_prefs";
    private static final String KEY_AUTO = "auto_theme_from_wallpaper";
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static int lastLum = -1;
    private static int lastHueBucket = -1;
    private static boolean watching = false;
    private static int appliedAccent = -1;

    private LiquidThemeAdapter() {
    }

    public static boolean isAutoThemeEnabled() {
        try {
            return prefs().getBoolean(KEY_AUTO, true);
        } catch (Throwable e) {
            return true;
        }
    }

    public static void setAutoThemeEnabled(boolean on) {
        try {
            prefs().edit().putBoolean(KEY_AUTO, on).apply();
        } catch (Throwable ignored) {
        }
        if (on) {
            startWatching();
            sampleAndApplyFromFrame();
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Average color of a bitmap via 1x1 bilinear downscale. */
    public static int averageColor(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return -1;
        try {
            Bitmap one = Bitmap.createScaledBitmap(bmp, 1, 1, true);
            int c = one.getPixel(0, 0);
            if (one != bmp) one.recycle();
            return c;
        } catch (Throwable e) {
            return -1;
        }
    }

    /** Computes a readable accent/bubble color for a given wallpaper average color. */
    public static int tunedColorForWallpaper(int avgColor) {
        float[] hsv = new float[3];
        Color.RGBToHSV(Color.red(avgColor), Color.green(avgColor), Color.blue(avgColor), hsv);
        float lum = 0.299f * Color.red(avgColor) + 0.587f * Color.green(avgColor) + 0.114f * Color.blue(avgColor);

        // If wallpaper is nearly gray/monochrome, keep LiquidGram brand purple hue.
        if (hsv[1] < 0.10f) {
            hsv[0] = 262f;
            hsv[1] = 0.55f;
        } else {
            hsv[1] = Math.max(0.48f, Math.min(0.86f, hsv[1] * 1.1f));
        }

        // Dark background -> brighter, lighter accent/bubbles. Bright background -> deeper, darker ones.
        if (lum < 65f) {
            hsv[2] = 0.95f;
            hsv[1] = Math.min(hsv[1], 0.62f);
        } else if (lum < 120f) {
            hsv[2] = 0.88f;
        } else if (lum < 175f) {
            hsv[2] = 0.76f;
        } else {
            hsv[2] = 0.60f;
            hsv[1] = Math.max(hsv[1], 0.68f);
        }
        return Color.HSVToColor(hsv);
    }

    public static void applyFromWallpaperAverage(int avgColor) {
        if (avgColor == -1 || !isAutoThemeEnabled()) return;
        int tuned = tunedColorForWallpaper(avgColor);
        int lum = Math.round(0.299f * Color.red(avgColor) + 0.587f * Color.green(avgColor) + 0.114f * Color.blue(avgColor));
        float[] hsv = new float[3];
        Color.RGBToHSV(Color.red(tuned), Color.green(tuned), Color.blue(tuned), hsv);
        int hueBucket = Math.round(hsv[0] / 8f);
        if (tuned == appliedAccent && Math.abs(lum - lastLum) < 22 && hueBucket == lastHueBucket) {
            return;
        }
        appliedAccent = tuned;
        lastLum = lum;
        lastHueBucket = hueBucket;
        AndroidUtilities.runOnUIThread(() -> {
            try {
                LiquidGlassBridge.applyAccentColor(tuned);
                Theme.refreshThemeColors();
            } catch (Throwable e) {
                FileLog.e("LiquidThemeAdapter: apply failed", e);
            }
        });
    }

    /** Applies immediately from thumbnail and schedules a check on actual video frames. */
    public static void onWallpaperApplied(Bitmap thumb) {
        if (!isAutoThemeEnabled()) return;
        int avg = averageColor(thumb);
        if (avg != -1) applyFromWallpaperAverage(avg);
        lastLum = -1;
        handler.removeCallbacks(watchRunnable);
        handler.postDelayed(LiquidThemeAdapter::sampleAndApplyFromFrameSafe, 2200);
        startWatching();
    }

    public static void startWatching() {
        handler.removeCallbacks(watchRunnable);
        handler.postDelayed(watchRunnable, 6000);
    }

    private static void sampleAndApplyFromFrameSafe() {
        if (isAutoThemeEnabled()) sampleAndApplyFromFrame();
    }

    private static void sampleAndApplyFromFrame() {
        try {
            Bitmap snap = LiquidWallpaperEngine.get().getCaptureBitmapSnapshot();
            int avg = averageColor(snap);
            if (avg != -1) applyFromWallpaperAverage(avg);
        } catch (Throwable ignored) {
        }
    }

    private static final Runnable watchRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                if (isAutoThemeEnabled() && LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
                    sampleAndApplyFromFrame();
                }
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 7000);
        }
    };
}
