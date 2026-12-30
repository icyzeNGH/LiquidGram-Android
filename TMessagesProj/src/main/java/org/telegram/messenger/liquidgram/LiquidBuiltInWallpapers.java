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

        Item(int index, String name, String tag, String key, String mixkitUrl, int thumbRes) {
            this.index = index;
            this.name = name;
            this.tag = tag;
            this.key = key;
            this.id = key;
            this.ghUrl = "https://github.com/icyzeNGH/LiquidGram-Android/releases/download/wallpapers-pack-v1/" + key + ".mp4";
            this.mixkitUrl = mixkitUrl;
            this.thumbRes = thumbRes;
        }

        public String videoUrl() {
            return mixkitUrl;
        }

        public boolean isAppliedUri(String uri) {
            return uri != null && (uri.equals(mixkitUrl) || uri.equals(ghUrl)
                    || uri.equals(getCachedVideoFile(this).getAbsolutePath()));
        }
    }

    public static final Item[] ITEMS = {
            new Item(1, "Туннель неона", "Неон", "wall_01", "https://assets.mixkit.co/videos/35700/35700-720.mp4", R.drawable.lg_wall_01),
            new Item(2, "Световые призмы", "Неон", "wall_02", "https://assets.mixkit.co/videos/35755/35755-720.mp4", R.drawable.lg_wall_02),
            new Item(3, "Энергия света", "Неон", "wall_03", "https://assets.mixkit.co/videos/35341/35341-720.mp4", R.drawable.lg_wall_03),
            new Item(4, "Неоновые формы", "Неон", "wall_04", "https://assets.mixkit.co/videos/35338/35338-720.mp4", R.drawable.lg_wall_04),
            new Item(5, "Неоновые искры", "Неон", "wall_06", "https://assets.mixkit.co/videos/18151/18151-720.mp4", R.drawable.lg_wall_05),
            new Item(6, "Ночной лес в дожде", "Дождь", "wall_07", "https://assets.mixkit.co/videos/22729/22729-720.mp4", R.drawable.lg_wall_06),
            new Item(7, "Дождь с крыши", "Дождь", "wall_08", "https://assets.mixkit.co/videos/2716/2716-720.mp4", R.drawable.lg_wall_07),
            new Item(8, "Дождь в фонтане", "Дождь", "wall_09", "https://assets.mixkit.co/videos/1751/1751-720.mp4", R.drawable.lg_wall_08),
            new Item(9, "Сверхновая", "Космос", "wall_10", "https://assets.mixkit.co/videos/10418/10418-720.mp4", R.drawable.lg_wall_09),
            new Item(10, "Туннель космоса", "Космос", "wall_11", "https://assets.mixkit.co/videos/31562/31562-720.mp4", R.drawable.lg_wall_10),
            new Item(11, "Туманность", "Космос", "wall_12", "https://assets.mixkit.co/videos/14185/14185-720.mp4", R.drawable.lg_wall_11),
            new Item(12, "Капли на воде", "Вода", "wall_13", "https://assets.mixkit.co/videos/106/106-720.mp4", R.drawable.lg_wall_12),
            new Item(13, "Огни ночного города", "Абстракт", "wall_14", "https://assets.mixkit.co/videos/30/30-720.mp4", R.drawable.lg_wall_13),
            new Item(14, "Геометрия цвета", "Абстракт", "wall_15", "https://assets.mixkit.co/videos/32879/32879-720.mp4", R.drawable.lg_wall_14)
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
        LiquidWallpaperEngine.get().refreshAllWallpaperViews();
        cfg.notifyListeners();
        downloadVideoIfNeeded(item);
    }

    /** Compatibility with older callers. */
    public static void applyItem(Item item) {
        applyInstant(item);
    }

    public static void downloadVideoIfNeeded(final Item item) {
        if (item == null || isVideoCached(item)) return;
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
