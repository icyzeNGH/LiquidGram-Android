package org.telegram.messenger.liquidgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in live video wallpapers. Tap applies IMMEDIATELY (cached local file if present,
 * otherwise direct Mixkit MP4 stream) and downloads the local MP4 in background for offline use.
 * Preview thumbnails are bundled inside the APK so they always render instantly.
 */
public final class LiquidBuiltInWallpapers {

    public static class Item {
        public final int index;
        public final String name;
        public final String tag;
        public final String key;
        public final String id;
        public final String ghUrl;
        public final String mixkitUrl;
        public final int thumbRes;
        public final int accentColor;

        Item(int index, String name, String tag, String key, String ghUrl, String mixkitUrl, int thumbRes) {
            this(index, name, tag, key, ghUrl, mixkitUrl, thumbRes, 0);
        }

        Item(int index, String name, String tag, String key, String ghUrl, String mixkitUrl, int thumbRes, int accentColor) {
            this.index = index;
            this.name = name;
            this.tag = tag;
            this.key = key;
            this.id = key;
            this.ghUrl = ghUrl;
            this.mixkitUrl = mixkitUrl;
            this.thumbRes = thumbRes;
            this.accentColor = accentColor;
        }

        public String videoUrl() {
            return mixkitUrl;
        }

        public boolean isAppliedUri(String uri) {
            return uri != null && (uri.equals(mixkitUrl) || uri.equals(ghUrl)
                    || uri.equals(getCachedVideoFile(this).getAbsolutePath()));
        }
    }

    public static String defaultVideoUri() {
        return rawUri(R.raw.lg_default_live);
    }

    private static String rawUri(int resId) {
        String pkg = ApplicationLoader.applicationContext != null ? ApplicationLoader.applicationContext.getPackageName() : "com.liquidgram.messenger";
        return "android.resource://" + pkg + "/" + resId;
    }

    public static final Item[] ITEMS = {
            new Item(0, "Северное сияние", "LiquidGram", "lg_aurora", defaultVideoUri(), defaultVideoUri(), R.drawable.lg_default_thumb),
            new Item(10, "Коралловый шёлк", "Акцент", "lg_wp_coral", rawUri(R.raw.lg_wp_coral), rawUri(R.raw.lg_wp_coral), R.drawable.lg_wp_coral_thumb, 0xFFFF9E7D),
            new Item(11, "Бирюзовое сияние", "Акцент", "lg_wp_mint", rawUri(R.raw.lg_wp_mint), rawUri(R.raw.lg_wp_mint), R.drawable.lg_wp_mint_thumb, 0xFF4CE8C2),
            new Item(12, "Индиго волны", "Акцент", "lg_wp_indigo", rawUri(R.raw.lg_wp_indigo), rawUri(R.raw.lg_wp_indigo), R.drawable.lg_wp_indigo_thumb, 0xFF9B95FF),
            new Item(13, "Пурпурный шёлк", "Акцент", "lg_wp_plum", rawUri(R.raw.lg_wp_plum), rawUri(R.raw.lg_wp_plum), R.drawable.lg_wp_plum_thumb, 0xFFB478FF),
            new Item(14, "Янтарное течение", "Акцент", "lg_wp_sunset", rawUri(R.raw.lg_wp_sunset), rawUri(R.raw.lg_wp_sunset), R.drawable.lg_wp_sunset_thumb, 0xFFF5B544),
            new Item(1, "Перламутровый шёлк", "Шёлк", "px_113148", rawUri(R.raw.px_live_1), rawUri(R.raw.px_live_1), R.drawable.px_thumb_1),
            new Item(2, "Тёплые переливы", "Шёлк", "px_75476", rawUri(R.raw.px_live_2), rawUri(R.raw.px_live_2), R.drawable.px_thumb_2),
            new Item(3, "Пурпурная волна", "Шёлк", "px_75348", rawUri(R.raw.px_live_3), rawUri(R.raw.px_live_3), R.drawable.px_thumb_3)
    };

    private static final LruCache<String, Bitmap> thumbCache = new LruCache<>(32);
    private static final Set<String> downloadingVideos = ConcurrentHashMap.newKeySet();

    private LiquidBuiltInWallpapers() {
    }

    public static Item randomItem() {
        return ITEMS[new java.util.Random().nextInt(ITEMS.length)];
    }

    public static Item itemByVideoUrl(String url) {
        if (url == null) return null;
        for (Item it : ITEMS) {
            if (url.equals(it.mixkitUrl) || url.equals(it.ghUrl)
                    || url.equals(getCachedVideoFile(it).getAbsolutePath())) {
                return it;
            }
        }
        return null;
    }

    public static boolean isItemActive(Item item) {
        LiquidGramConfig cfg = LiquidGramConfig.get();
        String uri = cfg.getWallpaperUri();
        return "video".equals(cfg.getWallpaperType()) && uri != null
                && (uri.equals(item.mixkitUrl) || uri.equals(item.ghUrl)
                    || uri.equals(getCachedVideoFile(item).getAbsolutePath()));
    }

    private static File cacheDir() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "maw_video_wallpapers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getCachedVideoFile(Item item) {
        return new File(cacheDir(), "video_" + item.key + ".mp4");
    }

    public static boolean isVideoCached(Item item) {
        if (item.mixkitUrl != null && item.mixkitUrl.startsWith("android.resource:")) return false;
        File f = getCachedVideoFile(item);
        return f.exists() && f.length() > 200_000;
    }

    public static boolean isDownloading(Item item) {
        return downloadingVideos.contains(item.key);
    }

    /** Local cached file path if already downloaded, else the direct MP4 URL (or original content URI). */
    public static String resolvePlaybackSource(String uri) {
        if (uri == null || uri.isEmpty()) return uri;
        Item item = itemByVideoUrl(uri);
        if (item != null && isVideoCached(item)) {
            return getCachedVideoFile(item).getAbsolutePath();
        }
        return uri;
    }

    /** Applies wallpaper right now and caches MP4 in background. */
    public static void applyInstant(final Item item) {
        if (item == null) return;
        LiquidGramConfig cfg = LiquidGramConfig.get();
        String source = isVideoCached(item) ? getCachedVideoFile(item).getAbsolutePath() : item.mixkitUrl;
        cfg.setWallpaperVideo(source);
        cfg.setLiveWallpaperEverywhere(true);
        if (item.accentColor != 0) {
            // Wallpapers tagged as accent-changing apply their matching accent (toggles, bubbles, UI) immediately.
            LiquidThemeAdapter.setAutoThemeEnabled(false);
            LiquidGlassBridge.applyAccentColor(item.accentColor);
        }
        LiquidWallpaperEngine.get().refreshAllWallpaperViews();
        cfg.notifyListeners();
        LiquidThemeAdapter.onWallpaperApplied(getThumb(item));
        downloadVideoIfNeeded(item);
    }

    /** Compatibility with older callers. */
    public static void applyItem(Item item) {
        applyInstant(item);
    }

    public static void downloadVideoIfNeeded(final Item item) {
        if (item == null || item.mixkitUrl.startsWith("android.resource:") || isVideoCached(item)) return;
        if (!downloadingVideos.add(item.key)) return;
        LiquidGramConfig.get().notifyListeners();
        new Thread(() -> {
            boolean ok = downloadToFile(item.ghUrl, item) || downloadToFile(item.mixkitUrl, item);
            downloadingVideos.remove(item.key);
            AndroidUtilities.runOnUIThread(() -> {
                LiquidGramConfig cfg = LiquidGramConfig.get();
                // Seamlessly switch to local file when background download finished for the active item.
                if (ok && item.isAppliedUri(cfg.getWallpaperUri())) {
                    cfg.setWallpaperVideo(getCachedVideoFile(item).getAbsolutePath());
                    LiquidWallpaperEngine.get().refreshAllWallpaperViews();
                }
                cfg.notifyListeners();
            });
        }).start();
    }

    private static boolean downloadToFile(String urlStr, Item item) {
        HttpURLConnection c = null;
        File part = new File(cacheDir(), "video_" + item.key + ".mp4.part");
        try {
            c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(45000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 LiquidGram-Android");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                c.disconnect();
                return false;
            }
            InputStream in = c.getInputStream();
            FileOutputStream out = new FileOutputStream(part);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            out.flush();
            out.close();
            in.close();
            c.disconnect();
            if (part.length() < 200_000) {
                part.delete();
                return false;
            }
            File target = getCachedVideoFile(item);
            if (target.exists()) target.delete();
            boolean renamed = part.renameTo(target);
            if (!renamed) part.delete();
            return renamed;
        } catch (Throwable e) {
            FileLog.e("LiquidGram: video download failed " + item.key, e);
            if (part.exists()) part.delete();
            if (c != null) c.disconnect();
            return false;
        }
    }

    public static long getCachedVideosBytes() {
        long sum = 0;
        for (Item it : ITEMS) {
            File f = getCachedVideoFile(it);
            if (f.exists()) sum += f.length();
        }
        return sum;
    }

    public static void clearVideoCache() {
        for (Item it : ITEMS) {
            File f = getCachedVideoFile(it);
            if (f.exists()) f.delete();
            File part = new File(cacheDir(), "video_" + it.key + ".mp4.part");
            if (part.exists()) part.delete();
        }
        LiquidGramConfig.get().notifyListeners();
    }

    public interface ThumbCallback {
        void onLoaded(String key, Bitmap bitmap);
    }

    public static Bitmap getThumbMemory(String key) {
        return thumbCache.get(key);
    }

    public static Bitmap getThumb(Item item) {
        Bitmap mem = thumbCache.get(item.key);
        if (mem != null && !mem.isRecycled()) return mem;
        try {
            Bitmap bmp = BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), item.thumbRes);
            if (bmp != null) thumbCache.put(item.key, bmp);
            return bmp;
        } catch (Throwable e) {
            return null;
        }
    }

    public static void loadThumb(final Item item, final ThumbCallback cb) {
        if (cb != null) cb.onLoaded(item.key, getThumb(item));
    }
}
