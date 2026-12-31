package org.telegram.messenger.liquidgram;

import android.graphics.Canvas;
import android.graphics.RectF;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.capture.IBlur3Capture;
import org.telegram.utils.glass.source.GlassSource;

/** Small static bridge called from patched upstream classes. */
public final class LiquidGlassBridge {

    private LiquidGlassBridge() {
    }

    public static boolean isFullGlass() {
        return LiquidGramConfig.get().isFullGlass();
    }

    /** Replaces high solid tints (~0.76-0.93) of liquid-glass surfaces with LiquidGram's glass tint alpha. */
    public static float glassAlpha(float originalAlpha) {
        if (!LiquidGramConfig.get().isFullGlass()) {
            return originalAlpha;
        }
        return LiquidGramConfig.get().getGlassTintAlpha();
    }

    public static int glassSourceColor(int color) {
        if (!LiquidGramConfig.get().isFullGlass()) {
            return color;
        }
        float a = LiquidGramConfig.get().isLiveWallpaperEverywhere() ? 0.16f : LiquidGramConfig.get().getGlassTintAlpha();
        return Theme.multAlpha(color, a);
    }

    /** Keeps window backgrounds translucent so the global live wallpaper shows underneath. */
    public static int viewBackgroundColor(int key, int color) {
        if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            return color;
        }
        if (key == Theme.key_windowBackgroundWhite || key == Theme.key_windowBackgroundGray
                || key == Theme.key_dialogBackgroundGray) {
            return 0x00000000;
        }
        return color;
    }

    public static int sectionCardColor(int color) {
        if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            return color;
        }
        int a = Math.round(LiquidGramConfig.get().getRowAlphaIdle() * 255f);
        return ColorUtils.setAlphaComponent(color, a);
    }

    public static IBlur3Capture wrapWallpaperCapture(IBlur3Capture inner, android.view.View contentView) {
        if (inner == null || inner instanceof LiquidCapture) {
            return inner;
        }
        return new LiquidCapture(inner, contentView);
    }

    private static class LiquidCapture implements IBlur3Capture {
        private final IBlur3Capture inner;
        private final android.view.View contentView;

        LiquidCapture(IBlur3Capture inner, android.view.View contentView) {
            this.inner = inner;
            this.contentView = contentView;
        }

        @Override
        public void capture(Canvas canvas, RectF position) {
            try {
                if (LiquidGramConfig.get().isLiveWallpaperEverywhere()
                        && LiquidWallpaperEngine.get().getActiveWallpaperView() != null) {
                    LiquidWallpaperEngine.get().drawWallpaperForCapture(canvas, contentView);
                }
            } catch (Throwable ignored) {
            }
            inner.capture(canvas, position);
        }
    }

    public static GlassSource wrapWallpaperGlassSource(GlassSource original) {
        if (!LiquidGramConfig.get().isLiveWallpaperInChats()) {
            return original;
        }
        return LiquidWallpaperEngine.get().createLiveGlassSource();
    }

    private static int sessionCustomAccentId = -1;

    /** Applies LiquidGram's default accent (or custom chosen accent) through Telegram's ThemeAccent pipeline. */
    public static void applyAccentColor(int color) {
        LiquidGramConfig.get().setAccentColor(color);
        try {
            Theme.ThemeInfo theme = Theme.getCurrentTheme();
            if (theme != null) {
                Theme.ThemeAccent accent = theme.getAccent(false);
                if (accent == null || accent.id != sessionCustomAccentId) {
                    accent = theme.getAccent(true);
                    if (accent != null) {
                        sessionCustomAccentId = accent.id;
                    }
                }
                if (accent != null) {
                    accent.accentColor = color;
                    accent.accentColor2 = 0;
                    accent.myMessagesAccentColor = color;
                    accent.myMessagesGradientAccentColor1 = 0;
                    accent.backgroundOverrideColor = -1;
                    accent.backgroundGradientOverrideColor1 = -1;
                    accent.backgroundGradientOverrideColor2 = -1;
                    accent.backgroundGradientOverrideColor3 = -1;
                    Theme.applyTheme(theme);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void ensureDefaultAccent() {
        // Deliberately a no-op: applying a theme while views attach can crash the UI.
        // The brand accent is already baked into ThemeColors; custom accents are applied from settings only.
        LiquidGramConfig cfg = LiquidGramConfig.get();
        if (!cfg.isDefaultAccentSeeded()) {
            cfg.setDefaultAccentSeeded(true);
        }
    }

    /** Makes direct themed window-background paints transparent while the global live wallpaper is on. */
    public static int backgroundForLiveWallpaper(int key, int color) {
        return viewBackgroundColor(key, color);
    }

    /** Draws the live wallpaper into a capture canvas (contentView coordinates). Returns false when it is off. */
    public static boolean drawWallpaperIntoCapture(Canvas canvas, android.view.View contentView) {
        try {
            if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
                return false;
            }
            LiquidWallpaperView view = LiquidWallpaperEngine.get().getActiveWallpaperView();
            if (view == null) {
                return false;
            }
            LiquidWallpaperEngine.get().drawWallpaperForCapture(canvas, contentView);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int viewBackgroundColorByValue(int color) {
        if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            return color;
        }
        if (color == Theme.getColor(Theme.key_windowBackgroundWhite)
                || color == Theme.getColor(Theme.key_windowBackgroundGray)) {
            return 0x00000000;
        }
        return color;
    }

    public static int dialogListScrimColor() {
        int base = Theme.getColor(Theme.key_windowBackgroundWhite);
        if (LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            return 0x00000000;
        }
        return base;
    }

    public static boolean isBubbleGlassEnabled() {
        LiquidGramConfig cfg = LiquidGramConfig.get();
        return cfg.isLiveWallpaperEverywhere() || cfg.isLiveWallpaperInChats();
    }

    private static final android.graphics.Paint glassBubbleBasePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Paint glassBubbleVeilPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Paint glassBubbleTintPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Paint glassBubbleStrokePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Matrix bubbleCanvasMatrix = new android.graphics.Matrix();
    private static final RectF bubbleDstRect = new RectF();
    private static final android.graphics.Rect bubbleSrcRect = new android.graphics.Rect();
    private static final float[] bubbleTmpPts = new float[2];
    private static final RectF bubbleTmpClip = new RectF();

    /** Draws a LiquidGlass bubble with real blurred live-wallpaper slice inside, natural colors and rim light. */
    public static void drawGlassBubble(org.telegram.ui.ActionBar.MessageDrawable md, Canvas canvas, boolean out, boolean selected, float cellAlpha) {
        float a = Math.max(0f, Math.min(1f, cellAlpha));
        if (a <= 0.01f) return;

        glassBubbleBasePaint.setStyle(android.graphics.Paint.Style.FILL);
        glassBubbleBasePaint.setColor(ColorUtils.setAlphaComponent(0xFF101B2F, Math.round(0.42f * a * 255f)));

        android.graphics.Path bubblePath = null;
        try { bubblePath = md.makePath(); } catch (Throwable ignored) { }
        android.graphics.Rect b = md.getBounds();

        if (bubblePath != null && b.width() > 0 && b.height() > 0) {
            canvas.save();
            canvas.clipPath(bubblePath);
            LiquidWallpaperView wv = LiquidWallpaperEngine.get().getActiveWallpaperView();
            android.graphics.Bitmap frame = LiquidWallpaperEngine.get().getCaptureBitmapSnapshot();
            boolean drewFrame = false;
            if (frame != null && !frame.isRecycled() && wv != null && wv.getWidth() > 0 && wv.getHeight() > 0) {
                try {
                    canvas.getMatrix(bubbleCanvasMatrix);
                    bubbleTmpPts[0] = b.left; bubbleTmpPts[1] = b.top;
                    float[] pts = bubbleTmpPts;
                    bubbleCanvasMatrix.mapPoints(pts);
                    float tx = pts[0] - b.left, ty = pts[1] - b.top;
                    float rw = wv.getWidth(), rh = wv.getHeight();
                    bubbleTmpClip.set(b.left + tx, b.top + ty, b.right + tx, b.bottom + ty);
                    RectF clip = bubbleTmpClip;
                    if (clip.intersect(0, 0, rw, rh) && clip.width() > 0.5f && clip.height() > 0.5f) {
                        bubbleDstRect.set(clip.left - tx, clip.top - ty, clip.right - tx, clip.bottom - ty);
                        int fw = frame.getWidth(), fh = frame.getHeight();
                        int sx1 = Math.max(0, Math.min(fw - 1, Math.round(clip.left / rw * fw)));
                        int sy1 = Math.max(0, Math.min(fh - 1, Math.round(clip.top / rh * fh)));
                        int sx2 = Math.max(sx1 + 1, Math.min(fw, Math.round(clip.right / rw * fw)));
                        int sy2 = Math.max(sy1 + 1, Math.min(fh, Math.round(clip.bottom / rh * fh)));
                        bubbleSrcRect.set(sx1, sy1, sx2, sy2);
                        canvas.drawBitmap(frame, bubbleSrcRect, bubbleDstRect, LiquidWallpaperEngine.get().getBitmapPaint());
                        drewFrame = true;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!drewFrame) {
                md.draw(canvas, glassBubbleBasePaint);
            } else {
                // Neutral frosted glass veil: natural desaturated contrast, not a solid color fill.
                glassBubbleVeilPaint.setColor(ColorUtils.setAlphaComponent(0xFF0E1628, Math.round((Theme.isCurrentThemeDark() ? 0.34f : 0.22f) * a * 255f)));
                canvas.drawRect(b.left, b.top, b.right, b.bottom, glassBubbleVeilPaint);
            }
            if (out) {
                int accent = LiquidGramConfig.get().getAccentColor();
                glassBubbleTintPaint.setColor(ColorUtils.setAlphaComponent(accent, Math.round((selected ? 0.20f : 0.12f) * a * 255f)));
                canvas.drawRect(b.left, b.top, b.right, b.bottom, glassBubbleTintPaint);
            }
            canvas.restore();
        } else {
            md.draw(canvas, glassBubbleBasePaint);
        }

        // Crisp glass rim stroke on exact bubble outline (with tail).
        glassBubbleStrokePaint.setStyle(android.graphics.Paint.Style.STROKE);
        glassBubbleStrokePaint.setStrokeWidth(AndroidUtilities.dp(1f));
        glassBubbleStrokePaint.setColor(ColorUtils.setAlphaComponent(0xFFFFFFFF, Math.round((selected ? 0.40f : 0.26f) * a * 255f)));
        md.draw(canvas, glassBubbleStrokePaint);
    }

    private static boolean adjustingTextColor = false;

    /** Makes message preview text bright and readable over translucent glass. */
    public static int adjustTextColor(int key, int original) {
        if (adjustingTextColor) return original;
        if (!LiquidGramConfig.get().isLiveWallpaperEverywhere() && !LiquidGramConfig.get().isLiveWallpaperInChats()) return original;
        try {
            if (key == Theme.key_chats_message || key == Theme.key_chats_message_threeLines || key == Theme.key_chats_messageArchived) {
                adjustingTextColor = true;
                return Theme.isCurrentThemeDark() ? 0xFFEDF2FA : 0xFF1F2A3C;
            }
        } catch (Throwable ignored) {
        } finally {
            adjustingTextColor = false;
        }
        return original;
    }

    public static boolean isTabsGlassEnabled() {
        return LiquidGramConfig.get().isLiveWallpaperEverywhere();
    }

    private static final android.graphics.Paint tabsPillPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Paint tabsPillStroke = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final RectF tabsPillRect = new RectF();

    public static void drawTabsGlassPill(Canvas canvas, float w, float h) {
        try {
            float l = AndroidUtilities.dp(9), r = w - AndroidUtilities.dp(9);
            float t = AndroidUtilities.dp(9), b = h - AndroidUtilities.dp(9);
            if (r <= l || b <= t) return;
            tabsPillRect.set(l, t, r, b);
            tabsPillPaint.setShader(null);
            tabsPillPaint.setColor(0x4D101B30); // ~30% dark frosted glass over live wallpaper
            canvas.drawRoundRect(tabsPillRect, AndroidUtilities.dp(16), AndroidUtilities.dp(16), tabsPillPaint);
            tabsPillStroke.setStyle(android.graphics.Paint.Style.STROKE);
            tabsPillStroke.setStrokeWidth(AndroidUtilities.dp(1f));
            tabsPillStroke.setColor(0x38FFFFFF);
            canvas.drawRoundRect(tabsPillRect, AndroidUtilities.dp(16), AndroidUtilities.dp(16), tabsPillStroke);
        } catch (Throwable ignored) {
        }
    }

    public static int filterTabTextColor(int original, boolean active) {
        if (LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            return active ? 0xFFFFFFFF : 0xE6FFFFFF;
        }
        return original;
    }

    public static int headerFadeOverlayAlpha(int original) {
        if (LiquidGramConfig.get().isLiveWallpaperEverywhere() && isFullGlass()) return 0;
        return original;
    }

    public static boolean drawWallpaperForGlassSource(Canvas canvas, float left, float top, float right, float bottom) {
        try {
            LiquidGramConfig cfg = LiquidGramConfig.get();
            if (!cfg.isLiveWallpaperEverywhere()) return false;
            LiquidWallpaperView view = LiquidWallpaperEngine.get().getActiveWallpaperView();
            String type = cfg.getWallpaperType();
            canvas.save();
            canvas.clipRect(left, top, right, bottom);
            boolean drawn = false;
            if ("video".equals(type) || "gif".equals(type)) {
                android.graphics.Bitmap frame = LiquidWallpaperEngine.get().getCaptureBitmapSnapshot();
                if (frame != null && !frame.isRecycled() && view != null && view.getWidth() > 0 && view.getHeight() > 0) {
                    float rw = view.getWidth(), rh = view.getHeight();
                    bubbleTmpClip.set(left, top, right, bottom);
                    RectF clip = bubbleTmpClip;
                    if (clip.intersect(0, 0, rw, rh)) {
                        int sx1 = Math.max(0, Math.min(frame.getWidth() - 1, Math.round(clip.left / rw * frame.getWidth())));
                        int sy1 = Math.max(0, Math.min(frame.getHeight() - 1, Math.round(clip.top / rh * frame.getHeight())));
                        int sx2 = Math.max(sx1 + 1, Math.min(frame.getWidth(), Math.round(clip.right / rw * frame.getWidth())));
                        int sy2 = Math.max(sy1 + 1, Math.min(frame.getHeight(), Math.round(clip.bottom / rh * frame.getHeight())));
                        canvas.drawBitmap(frame, new android.graphics.Rect(sx1, sy1, sx2, sy2), clip,
                                LiquidWallpaperEngine.get().getBitmapPaint());
                        drawn = true;
                    }
                }
            }
            if (!drawn) {
                float lw = view != null && view.getWidth() > 0 ? view.getWidth() : right;
                float lh = view != null && view.getHeight() > 0 ? view.getHeight() : bottom;
                LiquidWallpaperEngine.get().drawPreset(canvas, 0, 0, lw, lh, cfg.getWallpaperPreset());
            }
            LiquidWallpaperEngine.get().drawScrim(canvas, left, top, right - left, bottom - top);
            canvas.restore();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static android.graphics.RenderNode wallpaperLensNode;
    private static android.graphics.RenderEffect wallpaperLensEffect;
    private static int wallpaperLensNodeW = -1, wallpaperLensNodeH = -1;

    /** Draws a frosted blurred live-wallpaper frame into a glass RenderNode source so the lens body has real blur. */
    public static boolean drawBlurredWallpaperIntoCapture(Canvas canvas, android.view.View contentView) {
        try {
            if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) return false;
            LiquidWallpaperView view = LiquidWallpaperEngine.get().getActiveWallpaperView();
            if (view == null) return false;
            int w = contentView.getWidth(), h = contentView.getHeight();
            if (w <= 0 || h <= 0) return false;
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                if (wallpaperLensNode == null) {
                    wallpaperLensNode = new android.graphics.RenderNode("lgWallpaperLens");
                    wallpaperLensEffect = android.graphics.RenderEffect.createBlurEffect(AndroidUtilities.dp(14f), AndroidUtilities.dp(14f), android.graphics.Shader.TileMode.CLAMP);
                    wallpaperLensNode.setRenderEffect(wallpaperLensEffect);
                }
                if (wallpaperLensNodeW != w || wallpaperLensNodeH != h) {
                    wallpaperLensNodeW = w; wallpaperLensNodeH = h;
                    wallpaperLensNode.setPosition(0, 0, w, h);
                }
                Canvas rc = wallpaperLensNode.beginRecording();
                rc.drawColor(0xFF0E1628);
                LiquidWallpaperEngine.get().drawWallpaperForCapture(rc, contentView);
                wallpaperLensNode.endRecording();
                canvas.drawRenderNode(wallpaperLensNode);
                return true;
            }
            LiquidWallpaperEngine.get().drawWallpaperForCapture(canvas, contentView);
            return true;
        } catch (Throwable ignored) {
            return drawWallpaperIntoCapture(canvas, contentView);
        }
    }
}
