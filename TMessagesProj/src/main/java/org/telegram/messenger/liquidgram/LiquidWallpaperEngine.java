package org.telegram.messenger.liquidgram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.messenger.LiteMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.source.GlassSource;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared live-wallpaper renderer and registry. One primary wallpaper view lives in the root
 * ActionBarLayout; glass lenses and chat glass sample the same live frame.
 */
public class LiquidWallpaperEngine {

    public static final String[] PRESET_NAMES = {
            "Liquid Violet",
            "Aurora Borealis",
            "Neon Flow",
            "Sunset Glass",
            "Deep Ocean",
            "Rose Quartz"
    };

    private static final int[][] BASE_COLORS = {
            {0xFF160C2E, 0xFF331A5E},
            {0xFF04262B, 0xFF0B1F46},
            {0xFF1C082E, 0xFF080B26},
            {0xFF3B1028, 0xFF1D133B},
            {0xFF031C38, 0xFF09385A},
            {0xFF2B1020, 0xFF1D1436}
    };

    private static final int[][] BLOB_COLORS = {
            {0xFF9B72F2, 0xFFC084FC, 0xFF5B8DEF, 0xFFF472B6},
            {0xFF2DD4BF, 0xFF38BDF8, 0xFFA78BFA, 0xFF34D399},
            {0xFFF43F5E, 0xFFA855F7, 0xFF06B6D4, 0xFFF59E0B},
            {0xFFFB7185, 0xFFFDBA74, 0xFFC084FC, 0xFFFDE047},
            {0xFF0EA5E9, 0xFF38BDF8, 0xFF6366F1, 0xFF2DD4BF},
            {0xFFF9A8D4, 0xFFC4B5FD, 0xFFFDA4AF, 0xFF93C5FD}
    };

    private static LinearGradient[] baseShaders;
    private static RadialGradient[][] blobShaders;
    private static Paint basePaint;
    private static Paint blobPaint;
    private static Paint bitmapPaint;
    private static Paint scrimPaint;
    private static final Matrix shaderMatrix = new Matrix();
    private static final RectF dstRect = new RectF();
    private static final Rect clipTmp = new Rect();
    private static final int[] locA = new int[2];
    private static final int[] locB = new int[2];

    private static final LiquidWallpaperEngine instance = new LiquidWallpaperEngine();

    public static LiquidWallpaperEngine get() {
        return instance;
    }

    private final List<WeakReference<LiquidWallpaperView>> wallpaperViews = new ArrayList<>();
    private final List<WeakReference<GlassEngine>> glassEngines = new ArrayList<>();

    private Bitmap captureBitmap; // ~420px wide, reused for video/gif capture frames
    private Canvas captureCanvas;
    private volatile long frameCounter;
    private long lastHeavyCaptureMs;

    private LiquidWallpaperEngine() {
    }

    private static synchronized void ensureShaders() {
        if (baseShaders != null) {
            return;
        }
        baseShaders = new LinearGradient[PRESET_NAMES.length];
        blobShaders = new RadialGradient[PRESET_NAMES.length][4];
        for (int p = 0; p < PRESET_NAMES.length; p++) {
            baseShaders[p] = new LinearGradient(0, 0, 0, 1f,
                    BASE_COLORS[p][0], BASE_COLORS[p][1], Shader.TileMode.CLAMP);
            for (int b = 0; b < 4; b++) {
                int c = BLOB_COLORS[p][b];
                int c0 = (c & 0x00FFFFFF) | 0xFF000000;
                int c1 = (c & 0x00FFFFFF) | 0xA8000000;
                int c2 = (c & 0x00FFFFFF);
                blobShaders[p][b] = new RadialGradient(0f, 0f, 1f,
                        new int[]{c0, c1, c2}, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            }
        }
        basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        scrimPaint = new Paint();
    }

    public synchronized void drawPreset(Canvas canvas, float left, float top, float w, float h, int presetId) {
        if (canvas == null || w <= 0 || h <= 0) {
            return;
        }
        ensureShaders();
        int p = Math.max(0, Math.min(PRESET_NAMES.length - 1, presetId));

        baseShaders[p].setLocalMatrix(null);
        shaderMatrix.setScale(1f, h);
        shaderMatrix.postTranslate(0f, top);
        // scale X is identity since gradient vector is vertical from (0,0) to (0,1)
        shaderMatrix.reset();
        shaderMatrix.setScale(w, h);
        shaderMatrix.postTranslate(left, top);
        baseShaders[p].setLocalMatrix(shaderMatrix);
        basePaint.setShader(baseShaders[p]);
        canvas.drawRect(left, top, left + w, top + h, basePaint);
        basePaint.setShader(null);

        final float t = SystemClock.uptimeMillis() * 0.00022f;
        final float diag = Math.max(w, h);
        for (int b = 0; b < 4; b++) {
            float phase = t + b * 1.57f;
            float cx = left + w * (0.5f + 0.38f * (float) Math.sin(phase * (1.0f + b * 0.17f) + b * 1.3f));
            float cy = top + h * (0.5f + 0.38f * (float) Math.cos(phase * (0.83f + b * 0.13f) + b * 2.1f));
            float radius = diag * (0.42f + 0.10f * (float) Math.sin(phase * 1.4f + b));
            shaderMatrix.reset();
            shaderMatrix.setScale(radius, radius);
            shaderMatrix.postTranslate(cx, cy);
            blobShaders[p][b].setLocalMatrix(shaderMatrix);
            blobPaint.setShader(blobShaders[p][b]);
            canvas.drawCircle(cx, cy, radius, blobPaint);
        }
        blobPaint.setShader(null);
    }

    public synchronized void drawScrim(Canvas canvas, float left, float top, float w, float h) {
        ensureShaders();
        int dim = Math.round(LiquidGramConfig.get().getWallpaperDim() * 255f);
        if (dim <= 0) {
            return;
        }
        int base = Theme.isCurrentThemeDark() ? 0xFF000000 : 0xFFFFFFFF;
        scrimPaint.setColor((base & 0x00FFFFFF) | (dim << 24));
        canvas.drawRect(left, top, left + w, top + h, scrimPaint);
    }

    public int getScrimAlphaColor() {
        int dim = Math.round(LiquidGramConfig.get().getWallpaperDim() * 255f);
        int base = Theme.isCurrentThemeDark() ? 0xFF000000 : 0xFFFFFFFF;
        return (base & 0x00FFFFFF) | (dim << 24);
    }

    public synchronized void registerWallpaperView(LiquidWallpaperView view) {
        for (int i = wallpaperViews.size() - 1; i >= 0; i--) {
            LiquidWallpaperView v = wallpaperViews.get(i).get();
            if (v == null) {
                wallpaperViews.remove(i);
            } else if (v == view) {
                return;
            }
        }
        wallpaperViews.add(new WeakReference<>(view));
    }

    public synchronized void unregisterWallpaperView(LiquidWallpaperView view) {
        for (int i = wallpaperViews.size() - 1; i >= 0; i--) {
            LiquidWallpaperView v = wallpaperViews.get(i).get();
            if (v == null || v == view) {
                wallpaperViews.remove(i);
            }
        }
    }

    public synchronized LiquidWallpaperView getActiveWallpaperView() {
        for (int i = wallpaperViews.size() - 1; i >= 0; i--) {
            LiquidWallpaperView v = wallpaperViews.get(i).get();
            if (v == null) {
                wallpaperViews.remove(i);
                continue;
            }
            if (v.isAttachedToWindow() && v.getVisibility() == View.VISIBLE && v.getWidth() > 0) {
                return v;
            }
        }
        return null;
    }

    public void registerGlassEngine(GlassEngine engine) {
        if (engine == null) {
            return;
        }
        synchronized (glassEngines) {
            for (int i = glassEngines.size() - 1; i >= 0; i--) {
                GlassEngine e = glassEngines.get(i).get();
                if (e == null) {
                    glassEngines.remove(i);
                } else if (e == engine) {
                    return;
                }
            }
            glassEngines.add(new WeakReference<>(engine));
        }
    }

    public void unregisterGlassEngine(GlassEngine engine) {
        synchronized (glassEngines) {
            for (int i = glassEngines.size() - 1; i >= 0; i--) {
                GlassEngine e = glassEngines.get(i).get();
                if (e == null || e == engine) {
                    glassEngines.remove(i);
                }
            }
        }
    }

    /** Called on the UI thread by an active wallpaper view ticker. */
    public void tickFrame(LiquidWallpaperView sourceView) {
        try {
            frameCounter++;
            LiquidWallpaperView view = getActiveWallpaperView();
            if (view == null) {
                return;
            }
            String type = LiquidGramConfig.get().getWallpaperType();
            // Throttle expensive GPU readback + full glass re-capture to ~30Hz so UI scroll stays at native 120Hz.
            long nowMs = android.os.SystemClock.uptimeMillis();
            if (nowMs - lastHeavyCaptureMs < 40L) return;
            lastHeavyCaptureMs = nowMs;
            if ("video".equals(type) || "gif".equals(type)) {
                synchronized (this) {
                    ensureCaptureBitmap(view);
                    if (captureBitmap != null && !captureBitmap.isRecycled()) {
                        if ("video".equals(type) && view != null) {
                            view.updateCaptureBitmap(captureBitmap);
                        } else if ("gif".equals(type) && sourceView != null) {
                            sourceView.renderGifToBitmap(captureBitmap);
                        }
                    }
                }
            }
            synchronized (glassEngines) {
                for (int i = glassEngines.size() - 1; i >= 0; i--) {
                    GlassEngine e = glassEngines.get(i).get();
                    if (e == null) {
                        glassEngines.remove(i);
                        continue;
                    }
                    try {
                        e.invalidateScroll();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void ensureCaptureBitmap(LiquidWallpaperView view) {
        int w = 280;
        int h = 500;
        if (view != null && view.getWidth() > 0 && view.getHeight() > 0) {
            w = 280;
            h = Math.max(200, Math.round(280f * view.getHeight() / view.getWidth()));
        }
        if (captureBitmap == null || captureBitmap.isRecycled()
                || captureBitmap.getWidth() != w || captureBitmap.getHeight() != h) {
            captureBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            captureCanvas = new Canvas(captureBitmap);
        }
    }

    /** Draws the live wallpaper aligned to the screen coordinates of contentView (used inside glass capture). */
    public void drawWallpaperForCapture(Canvas canvas, View contentView) {
        if (canvas == null || contentView == null) {
            return;
        }
        try {
            LiquidGramConfig cfg = LiquidGramConfig.get();
            LiquidWallpaperView view = getActiveWallpaperView();
            String type = cfg.getWallpaperType();
            View root = contentView.getRootView();
            int[] rLoc = new int[2];
            int[] cLoc = new int[2];
            root.getLocationInWindow(rLoc);
            contentView.getLocationInWindow(cLoc);
            float rw = root.getWidth() > 0 ? root.getWidth() : contentView.getWidth();
            float rh = root.getHeight() > 0 ? root.getHeight() : contentView.getHeight();
            float dx = rLoc[0] - cLoc[0];
            float dy = rLoc[1] - cLoc[1];
            drawContent(canvas, dx, dy, rw, rh, type, view);
            drawScrim(canvas, dx, dy, rw, rh);
        } catch (Throwable ignored) {
        }
    }

    public synchronized Bitmap getCaptureBitmapSnapshot() {
        return captureBitmap;
    }

    public synchronized Paint getBitmapPaint() {
        ensureShaders();
        return bitmapPaint;
    }

    private void drawContent(Canvas canvas, float l, float t, float w, float h, String type, LiquidWallpaperView view) {
        if ("video".equals(type) || "gif".equals(type)) {
            Bitmap frame = captureBitmap;
            if (frame != null && !frame.isRecycled() && frame.getWidth() > 0 && frame.getHeight() > 0
                    && view != null && view.getWidth() > 0 && view.getHeight() > 0) {
                float rw = view.getWidth(), rh = view.getHeight();
                float cl = l, ct = t, cr = l + w, cb = t + h;
                if (cr > rw) cr = rw;
                if (cb > rh) cb = rh;
                if (cl < 0) cl = 0;
                if (ct < 0) ct = 0;
                if (cr > cl + 0.5f && cb > ct + 0.5f) {
                    int sx1 = Math.max(0, Math.min(frame.getWidth() - 1, Math.round(cl / rw * frame.getWidth())));
                    int sy1 = Math.max(0, Math.min(frame.getHeight() - 1, Math.round(ct / rh * frame.getHeight())));
                    int sx2 = Math.max(sx1 + 1, Math.min(frame.getWidth(), Math.round(cr / rw * frame.getWidth())));
                    int sy2 = Math.max(sy1 + 1, Math.min(frame.getHeight(), Math.round(cb / rh * frame.getHeight())));
                    dstRect.set(cl, ct, cr, cb);
                    clipTmp.set(sx1, sy1, sx2, sy2);
                    canvas.drawBitmap(frame, clipTmp, dstRect, bitmapPaint);
                    return;
                }
            }
        }
        drawPreset(canvas, l, t, w, h, LiquidGramConfig.get().getWallpaperPreset());
    }

    public GlassSource createLiveGlassSource() {
        return new GlassSource() {
            @Override
            public void draw(@NonNull Canvas canvas, float left, float top, float right, float bottom) {
                if (right <= left || bottom <= top) {
                    return;
                }
                try {
                    LiquidGramConfig cfg = LiquidGramConfig.get();
                    LiquidWallpaperView view = getActiveWallpaperView();
                    String type = cfg.getWallpaperType();
                    // Align preset to the full wallpaper area rather than each small glass piece.
                    if (!"video".equals(type) && !"gif".equals(type)) {
                        float lw = view != null && view.getWidth() > 0 ? view.getWidth() : right;
                        float lh = view != null && view.getHeight() > 0 ? view.getHeight() : bottom;
                        canvas.save();
                        canvas.clipRect(left, top, right, bottom);
                        drawPreset(canvas, 0, 0, lw, lh, cfg.getWallpaperPreset());
                        canvas.restore();
                    } else {
                        drawContent(canvas, left, top, right - left, bottom - top, type, view);
                    }
                    drawScrim(canvas, left, top, right - left, bottom - top);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public long getGenerationId() {
                return frameCounter;
            }
        };
    }

    /** Draws the preset in window-root coordinates so multiple views and glass captures never mismatch. */
    public void drawPresetAligned(Canvas canvas, int viewW, int viewH, View view) {
        try {
            View root = view != null ? view.getRootView() : null;
            int rw = root != null && root.getWidth() > 0 ? root.getWidth() : viewW;
            int rh = root != null && root.getHeight() > 0 ? root.getHeight() : viewH;
            float vx = 0f, vy = 0f;
            if (root != null) {
                int[] rLoc = new int[2];
                int[] vLoc = new int[2];
                root.getLocationInWindow(rLoc);
                view.getLocationInWindow(vLoc);
                vx = vLoc[0] - rLoc[0];
                vy = vLoc[1] - rLoc[1];
            }
            drawPreset(canvas, -vx, -vy, rw, rh, LiquidGramConfig.get().getWallpaperPreset());
        } catch (Throwable ignored) {
            drawPreset(canvas, 0, 0, viewW, viewH, LiquidGramConfig.get().getWallpaperPreset());
        }
    }

    public void refreshAllWallpaperViews() {
        for (java.lang.ref.WeakReference<LiquidWallpaperView> ref : wallpaperViews) {
            LiquidWallpaperView v = ref.get();
            if (v != null) {
                v.refreshFromConfig();
            }
        }
    }
}
