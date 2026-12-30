package org.telegram.messenger.liquidgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in live video wallpapers from LiquidGram / MawGram PC (21 verified Mixkit 720p MP4).
 * Streams immediately from CDN URL and downloads a local MP4 copy into cache for offline playback.
 */
public final class LiquidBuiltInWallpapers {

    public static class Item {
        public final int index; // 1..21 like desktop Maw::LiveWallpapers
        public final String name;
        public final String tag;
        public final String id;

        Item(int index, String name, String tag, String id) {
            this.index = index;
            this.name = name;
            this.tag = tag;
            this.id = id;
        }

        public String videoUrl() {
            return "https://assets.mixkit.co/videos/" + id + "/" + id + "-720.mp4";
        }

        public String thumbUrl() {
            return "https://assets.mixkit.co/videos/" + id + "/" + id + "-thumb-720-0.jpg";
        }
    }

    public static final Item[] ITEMS = {
            new Item(1, "Неон I", "Неон", "35327"),
            new Item(2, "Неон II", "Неон", "18151"),
            new Item(3, "Неон III", "Неон", "35644"),
            new Item(4, "Неон IV", "Неон", "35338"),
            new Item(5, "Космос I", "Космос", "18791"),
            new Item(6, "Космос II", "Космос", "29351"),
            new Item(7, "Космос III", "Космос", "45020"),
            new Item(8, "Космос IV", "Космос", "14185"),
            new Item(9, "Абстракт I", "Абстракт", "31497"),
            new Item(10, "Абстракт II", "Абстракт", "31562"),
            new Item(11, "Абстракт III", "Абстракт", "14165"),
            new Item(12, "Ночной дождь I", "Дождь", "25375"),
            new Item(13, "Ночной дождь II", "Дождь", "6890"),
            new Item(14, "Ночной город", "Ночь", "30605"),
            new Item(15, "Ночные огни", "Ночь", "48525"),
            new Item(16, "Океан I", "Океан", "15209"),
            new Item(17, "Океан II", "Океан", "15169"),
            new Item(18, "Волны", "Океан", "44974"),
            new Item(19, "Прибой", "Океан", "9294"),
            new Item(20, "Зимний снег", "Зима", "28844"),
            new Item(21, "Огонь и искры", "Огонь", "45676")
    };

    private static final LruCache<String, Bitmap> thumbCache = new LruCache<>(32);
    private static final Set<String> downloadingVideos = ConcurrentHashMap.newKeySet();
    private static final Set<String> downloadingThumbs = ConcurrentHashMap.newKeySet();

    private LiquidBuiltInWallpapers() {
    }

    public static Item findById(String id) {
        if (id == null) {
            return null;
        }
        for (Item it : ITEMS) {
            if (it.id.equals(id)) {
                return it;
            }
        }
        return null;
    }

    public static Item itemByVideoUrl(String url) {
        if (url == null || !url.contains("assets.mixkit.co/videos/")) {
            return null;
        }
        for (Item it : ITEMS) {
            if (url.equals(it.videoUrl())) {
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
        return new File(cacheDir(), "video_" + item.id + ".mp4");
    }

    public static boolean isVideoCached(Item item) {
        File f = getCachedVideoFile(item);
        return f.exists() && f.length() > 500_000;
    }

    /** Resolves a wallpaper URI to a cached local file path when the MP4 has already been downloaded. */
    public static String resolvePlaybackSource(String uri) {
        if (uri == null || uri.isEmpty()) {
            return uri;
        }
        Item item = itemByVideoUrl(uri);
        if (item != null && isVideoCached(item)) {
            return getCachedVideoFile(item).getAbsolutePath();
        }
        return uri;
    }

    public static void applyItem(Item item) {
        LiquidGramConfig cfg = LiquidGramConfig.get();
        cfg.setWallpaperVideo(item.videoUrl());
        cfg.setLiveWallpaperEverywhere(true);
        downloadVideoIfNeeded(item);
    }

    public static void downloadVideoIfNeeded(final Item item) {
        if (item == null || isVideoCached(item)) {
            return;
        }
        if (!downloadingVideos.add(item.id)) {
            return;
        }
        new Thread(() -> {
            try {
                final File target = getCachedVideoFile(item);
                final File part = new File(target.getParentFile(), target.getName() + ".part");
                HttpURLConnection c = (HttpURLConnection) new URL(item.videoUrl()).openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(60000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 LiquidGram-Android");
                int code = c.getResponseCode();
                if (code >= 200 && code < 300) {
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
                    if (part.length() > 500_000) {
                        if (target.exists()) {
                            target.delete();
                        }
                        part.renameTo(target);
                    }
                }
                c.disconnect();
            } catch (Throwable e) {
                FileLog.e("LiquidGram: video wallpaper download failed " + item.id, e);
            } finally {
                downloadingVideos.remove(item.id);
                AndroidUtilities.runOnUIThread(() -> LiquidGramConfig.get().notifyListeners());
            }
        }).start();
    }

    public static long getCachedVideosBytes() {
        long sum = 0;
        for (Item it : ITEMS) {
            File f = getCachedVideoFile(it);
            if (f.exists()) {
                sum += f.length();
            }
        }
        return sum;
    }

    public static void clearVideoCache() {
        for (Item it : ITEMS) {
            File f = getCachedVideoFile(it);
            if (f.exists()) {
                f.delete();
            }
            File part = new File(cacheDir(), "video_" + it.id + ".mp4.part");
            if (part.exists()) {
                part.delete();
            }
        }
        // Keep currently playing video playable by re-downloading on next launch if still selected.
        downloadVideoIfNeededByCurrentSelection();
    }

    private static void downloadVideoIfNeededByCurrentSelection() {
        Item current = itemByVideoUrl(LiquidGramConfig.get().getWallpaperUri());
        if (current != null) {
            downloadVideoIfNeeded(current);
        }
    }

    public interface ThumbCallback {
        void onLoaded(String key, Bitmap bitmap);
    }

    public static Bitmap getThumbMemory(String key) {
        return thumbCache.get(key);
    }

    public static void loadThumb(final Item item, final ThumbCallback cb) {
        final String key = item.id;
        Bitmap mem = thumbCache.get(key);
        if (mem != null) {
            if (cb != null) {
                cb.onLoaded(key, mem);
            }
            return;
        }
        if (!downloadingThumbs.add(key)) {
            return;
        }
        new Thread(() -> {
            try {
                final File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "maw_thumbs");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                final File file = new File(dir, "thumb_" + key + ".jpg");
                Bitmap bmp = null;
                if (file.exists() && file.length() > 1000) {
                    bmp = BitmapFactory.decodeFile(file.getAbsolutePath());
                }
                if (bmp == null) {
                    HttpURLConnection c = (HttpURLConnection) new URL(item.thumbUrl()).openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(15000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 LiquidGram-Android");
                    if (c.getResponseCode() == 200) {
                        InputStream in = c.getInputStream();
                        byte[] data = readBytes(in);
                        in.close();
                        bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bmp != null) {
                            FileOutputStream out = new FileOutputStream(file);
                            out.write(data);
                            out.close();
                        }
                    }
                    c.disconnect();
                }
                if (bmp != null) {
                    thumbCache.put(key, bmp);
                }
                final Bitmap result = bmp;
                AndroidUtilities.runOnUIThread(() -> {
                    if (cb != null) {
                        cb.onLoaded(key, result);
                    }
                });
            } catch (Throwable e) {
                FileLog.e("LiquidGram: thumb load failed", e);
                AndroidUtilities.runOnUIThread(() -> {
                    if (cb != null) {
                        cb.onLoaded(key, null);
                    }
                });
            } finally {
                downloadingThumbs.remove(key);
            }
        }).start();
    }

    private static byte[] readBytes(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > 4_000_000) {
                break;
            }
        }
        return out.toByteArray();
    }
}
