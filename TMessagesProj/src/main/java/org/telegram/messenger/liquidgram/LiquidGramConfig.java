package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * LiquidGram Android configuration. Mirrors the spirit of the desktop LiquidGram fork
 * (accent #9B72F2, translucent rows ~24% idle, profile backgrounds off by default) and
 * adds full LiquidGlass and global live wallpapers.
 */
public class LiquidGramConfig {

    public static final int BRAND_ACCENT = 0xFF9B72F2;

    private static final LiquidGramConfig instance = new LiquidGramConfig();

    public static LiquidGramConfig get() {
        return instance;
    }

    private volatile SharedPreferences prefs;
    private boolean migrated101;
    private volatile boolean runtimeSafeMode;

    public void setRuntimeSafeMode(boolean v) { runtimeSafeMode = v; }
    public boolean isRuntimeSafeMode() { return runtimeSafeMode; }
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private LiquidGramConfig() {
    }

    private SharedPreferences prefs() {
        SharedPreferences p = prefs;
        if (p == null) {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return null;
            }
            p = ctx.getSharedPreferences("liquidgram_prefs", Context.MODE_PRIVATE);
            prefs = p;
        }
        return p;
    }

    private boolean getBoolean(String key, boolean def) {
        SharedPreferences p = prefs();
        if (p == null) {
            return def;
        }
        try {
            return p.getBoolean(key, def);
        } catch (Throwable e) {
            return def;
        }
    }

    private void putBoolean(String key, boolean value) {
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        try {
            p.edit().putBoolean(key, value).apply();
        } catch (Throwable ignored) {
        }
    }

    private float getFloat(String key, float def) {
        SharedPreferences p = prefs();
        if (p == null) {
            return def;
        }
        try {
            return p.getFloat(key, def);
        } catch (Throwable e) {
            return def;
        }
    }

    private void putFloat(String key, float value) {
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        try {
            p.edit().putFloat(key, value).apply();
        } catch (Throwable ignored) {
        }
    }

    private int getInt(String key, int def) {
        SharedPreferences p = prefs();
        if (p == null) {
            return def;
        }
        try {
            return p.getInt(key, def);
        } catch (Throwable e) {
            return def;
        }
    }

    private void putInt(String key, int value) {
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        try {
            p.edit().putInt(key, value).apply();
        } catch (Throwable ignored) {
        }
    }

    private String getString(String key, String def) {
        SharedPreferences p = prefs();
        if (p == null) {
            return def;
        }
        try {
            String v = p.getString(key, def);
            return v == null ? def : v;
        } catch (Throwable e) {
            return def;
        }
    }

    public boolean isFullGlass() {
        if (runtimeSafeMode) return false;
        return getBoolean("full_glass", true);
    }

    public void setFullGlass(boolean value) {
        putBoolean("full_glass", value);
        notifyListeners();
    }

    public boolean isLiveWallpaperEverywhere() {
        if (runtimeSafeMode) return false;
        return getBoolean("live_wallpaper_everywhere", true);
    }

    public void setLiveWallpaperEverywhere(boolean value) {
        putBoolean("live_wallpaper_everywhere", value);
        notifyListeners();
    }

    public boolean isLiveWallpaperInChats() {
        if (runtimeSafeMode) return false;
        return getBoolean("live_wallpaper_in_chats", true);
    }

    public void setLiveWallpaperInChats(boolean value) {
        putBoolean("live_wallpaper_in_chats", value);
        notifyListeners();
    }

    /** Desktop LiquidGram: margy_profile_gradients, default false (off). */
    public boolean isProfileGradients() {
        return getBoolean("profile_gradients", false);
    }

    public void setProfileGradients(boolean value) {
        putBoolean("profile_gradients", value);
        notifyListeners();
    }

    public float getGlassTintAlpha() {
        return clamp(getFloat("glass_tint_alpha", 0.28f), 0.08f, 0.85f);
    }

    public float getBubbleGlassAlpha() {
        return clamp(getFloat("bubble_glass_alpha", 0.20f), 0.05f, 0.60f);
    }

    public void setBubbleGlassAlpha(float value) {
        putFloat("bubble_glass_alpha", clamp(value, 0.05f, 0.60f));
        notifyListeners();
    }

    public void setGlassTintAlpha(float value) {
        putFloat("glass_tint_alpha", clamp(value, 0.08f, 0.85f));
        notifyListeners();
    }

    public float getRowAlphaIdle() {
        return clamp(getFloat("row_alpha_idle", 0.24f), 0.05f, 0.70f);
    }

    public void setRowAlphaIdle(float value) {
        putFloat("row_alpha_idle", clamp(value, 0.05f, 0.70f));
        notifyListeners();
    }

    public float getWallpaperDim() {
        return clamp(getFloat("wallpaper_dim", 0.35f), 0f, 0.80f);
    }

    public void setWallpaperDim(float value) {
        putFloat("wallpaper_dim", clamp(value, 0f, 0.80f));
        notifyListeners();
    }

    public int getWallpaperFps() {
        return Math.max(10, Math.min(120, getInt("wallpaper_fps", 60)));
    }

    public void setWallpaperFps(int value) {
        putInt("wallpaper_fps", Math.max(10, Math.min(120, value)));
        notifyListeners();
    }

    /** "preset", "video" or "gif". */
    public String getWallpaperType() {
        return getString("wallpaper_type", "video");
    }

    public String getWallpaperUri() {
        return getString("wallpaper_uri", LiquidBuiltInWallpapers.defaultVideoUri());
    }

    /** LiquidGram 1.0.0: makes the signature aurora wallpaper the default once on upgrade. */
    public void applySignatureWallpaperOnce() {
        SharedPreferences p = prefs();
        if (p == null) return;
        try {
            if (!p.getBoolean("lg_100_aurora_default_done", false)) {
                p.edit().putBoolean("lg_100_aurora_default_done", true)
                        .putString("wallpaper_type", "video")
                        .putString("wallpaper_uri", LiquidBuiltInWallpapers.defaultVideoUri())
                        .putBoolean("live_wallpaper_everywhere", true)
                        .putBoolean("live_wallpaper_in_chats", true).apply();
                notifyListeners();
                LiquidWallpaperEngine.get().refreshAllWallpaperViews();
                LiquidThemeAdapter.onWallpaperApplied(LiquidBuiltInWallpapers.getThumb(LiquidBuiltInWallpapers.ITEMS[0]));
            }
        } catch (Throwable ignored) {
        }
    }

    public void applyFpsMigrationOnce() {
        if (migrated101) return;
        migrated101 = true;
        SharedPreferences p = prefs();
        if (p == null) return;
        if (!p.getBoolean("lg_101_fps_migrated", false)) {
            p.edit().putBoolean("lg_101_fps_migrated", true).putInt("wallpaper_fps", 60).apply();
        }
    }

    public void setWallpaperVideo(String uri) {
        prefsPutWallpaper("video", uri);
        notifyListeners();
    }

    public void setWallpaperGif(String uri) {
        prefsPutWallpaper("gif", uri);
        notifyListeners();
    }

    private void prefsPutWallpaper(String type, String uri) {
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        try {
            p.edit().putString("wallpaper_type", type).putString("wallpaper_uri", uri == null ? "" : uri).apply();
        } catch (Throwable ignored) {
        }
    }

    public int getWallpaperPreset() {
        return getInt("wallpaper_preset", 0);
    }

    public void setWallpaperPreset(int preset) {
        SharedPreferences p = prefs();
        if (p != null) {
            try {
                p.edit().putString("wallpaper_type", "preset").putInt("wallpaper_preset", preset).apply();
            } catch (Throwable ignored) {
            }
        }
        notifyListeners();
    }

    public int getAccentColor() {
        return getInt("accent_color", BRAND_ACCENT);
    }

    public void setAccentColor(int color) {
        putInt("accent_color", color | 0xFF000000);
    }

    public boolean isDefaultAccentSeeded() {
        return getBoolean("accent_seeded", false);
    }

    public void setDefaultAccentSeeded(boolean value) {
        putBoolean("accent_seeded", value);
    }

    public void addListener(Runnable r) {
        if (r != null && !listeners.contains(r)) {
            listeners.add(r);
        }
    }

    public void removeListener(Runnable r) {
        listeners.remove(r);
    }

    public void notifyListeners() {
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }

    private static float clamp(float v, float min, float max) {
        if (Float.isNaN(v)) {
            return min;
        }
        return Math.max(min, Math.min(max, v));
    }
}
