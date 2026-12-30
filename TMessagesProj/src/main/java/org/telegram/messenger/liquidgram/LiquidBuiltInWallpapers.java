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
 * Short built-in live video wallpapers. MP4s are hosted on GitHub Releases (wallpapers-pack-v1)
 * with a Mixkit CDN fallback and bundled preview images inside the APK.
 * Videos are downloaded to a local file BEFORE being applied to MediaPlayer.
 */
public final class LiquidBuiltInWallpapers {

    public static class Item {
        public final int index;
        public final String name;
        public final String tag;
        public final String key;
        public final String ghUrl;
        public final String mixkitUrl;
        public final int thumbRes;

        Item(int index, String name, String tag, String key, String mixkitUrl, int thumbRes) {
            this.index = index;
            this.name = name;
            this.tag = tag;
            this.key = key;
            this.ghUrl = "https://github.com/icyzeNGH/LiquidGram-Android/releases/download/wallpapers-pack-v1/" + key + ".mp4";
            this.mixkitUrl = mixkitUrl;
            this.thumbRes = thumbRes;
        }

        public String videoUrl() {
            return ghUrl;
        }

        public boolean isApplied(String wallpaperUri) {
            if (wallpaperUri == null) return false;
            return wallpaperUri.equals(getCachedVideoFile(this).getAbsolutePath())
                    || wallpaperUri.equals(ghUrl) || wallpaperUri.equals(mixkitUrl);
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

    public static Item findById(String id) {
        if (id == null) return null;
        for (Item it : ITEMS) {
            if (it.key.equals(id)) return it;
        }
        return null;
    }

    public static Item itemByVideoUrl(String url) {
        if (url == null) return null;
        for (Item it : ITEMS) {
            if (url.equals(it.ghUrl) || url.equals(it.mixkitUrl)
                    || url.equals(getCachedVideoFile(it).getAbsolutePath())) {
                return it;
            }
        }
        return null;
    }

    private static File cacheDir() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "maw_video_wallpapers");
        if (!dir.exists()) {
            dir.mkdirs();
        }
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

    /** Returns local absolute path for playback, or null when the file has not been downloaded yet. */
    public static String resolvePlaybackSource(String uri) {
        if (uri == null || uri.isEmpty()) return null;
        if (uri.startsWith("/")) {
            return new File(uri).exists() ? uri : null;
        }
        Item item = itemByVideoUrl(uri);
        if (item != null && isVideoCached(item)) {
            return getCachedVideoFile(item).getAbsolutePath();
        }
        return uri.startsWith("content:") ? uri : null;
    }

    public static void applyItem(Item item) {
        if (item == null) return;
        if (isVideoCached(item)) {
            applyLocal(item);
            return;
        }
        if (!downloadingVideos.add(item.key)) {
            toast("Уже скачиваю «" + item.name + "»…");
            return;
        }
        LiquidGramConfig.get().notifyListeners();
        toast("Скачиваю видео-обои «" + item.name + "»…");
        new Thread(() -> {
            boolean ok = downloadToFile(item.ghUrl, item) || downloadToFile(item.mixkitUrl, item);
            downloadingVideos.remove(item.key);
            AndroidUtilities.runOnUIThread(() -> {
                if (ok && isVideoCached(item)) {
                    applyLocal(item);
                    toast("Живые обои включены: " + item.name);
                } else {
                    toast("Не удалось скачать «" + item.name + "». Попробуй ещё раз.");
                    LiquidGramConfig.get().notifyListeners();
                }
            });
        }).start();
    }

    private static void applyLocal(Item item) {
        LiquidGramConfig cfg = LiquidGramConfig.get();
        cfg.setWallpaperVideo(getCachedVideoFile(item).getAbsolutePath());
        cfg.setLiveWallpaperEverywhere(true);
        LiquidWallpaperEngine.get().refreshAllWallpaperViews();
        cfg.notifyListeners();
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
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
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
            if (!renamed) {
                part.delete();
            }
            return renamed;
        } catch (Throwable e) {
            FileLog.e("LiquidGram: video download failed " + item.key, e);
            if (part.exists()) part.delete();
            if (c != null) c.disconnect();
            return false;
        }
    }

    private static void toast(String text) {
        try {
            AndroidUtilities.runOnUIThread(() ->
                    android.widget.Toast.makeText(ApplicationLoader.applicationContext, text, android.widget.Toast.LENGTH_SHORT).show());
        } catch (Throwable ignored) {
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
        Bitmap bmp = getThumb(item);
        if (cb != null) {
            cb.onLoaded(item.key, bmp);
        }
    }
}
