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
        try { return LiquidGramConfig.get().isFullGlass(); } catch (Throwable t) { return false; }
    }

    /** Replaces high solid tints (~0.76-0.93) of liquid-glass surfaces with LiquidGram's glass tint alpha. */
    public static float glassAlpha(float originalAlpha) {
        try {
            if (!LiquidGramConfig.get().isFullGlass()) return originalAlpha;
            return LiquidGramConfig.get().getGlassTintAlpha();
        } catch (Throwable t) { return originalAlpha; }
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
        try { return viewBackgroundColorByValueSafe(color); } catch (Throwable t) { return color; }
    }
    private static int viewBackgroundColorByValueSafe(int color) {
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
    private static final android.graphics.Matrix bubbleShaderMat = new android.graphics.Matrix();
    private static final android.graphics.Rect glassSrcRect = new android.graphics.Rect();

    private static android.graphics.BitmapShader bubbleShader;
    private static android.graphics.Bitmap bubbleShaderBitmap;

    private static android.graphics.Bitmap bubbleBlurredFrame;
    private static android.graphics.RenderNode bubbleBlurNode;
    private static long lastBubbleBlurMs = -1;
    private static android.graphics.LinearGradient bubbleRimGradient;
    private static float bubbleRimW = -1, bubbleRimH = -1, bubbleRimL = -1, bubbleRimT = -1;
    private static boolean bubbleRimAccent = false, bubbleRimDark = true;

    private static android.graphics.Bitmap getBubbleBlurredFrame(android.graphics.Bitmap frame) {
        if (android.os.Build.VERSION.SDK_INT < 31 || frame == null || frame.isRecycled() || frame.getWidth() <= 0 || frame.getHeight() <= 0) {
            return null;
        }
        long now = android.os.SystemClock.uptimeMillis();
        boolean sizeChanged = bubbleBlurredFrame == null || bubbleBlurredFrame.getWidth() != frame.getWidth() || bubbleBlurredFrame.getHeight() != frame.getHeight();
        if (sizeChanged) {
            bubbleBlurredFrame = android.graphics.Bitmap.createBitmap(frame.getWidth(), frame.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            lastBubbleBlurMs = -1;
        }
        if (bubbleBlurredFrame.isRecycled()) return null;
        if (sizeChanged || now - lastBubbleBlurMs > 90L) {
            lastBubbleBlurMs = now;
            try {
                if (bubbleBlurNode == null) {
                    bubbleBlurNode = new android.graphics.RenderNode("lgBubbleBlur");
                    float r = Math.max(6f, frame.getWidth() * 0.025f);
                    bubbleBlurNode.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.CLAMP));
                }
                bubbleBlurNode.setPosition(0, 0, frame.getWidth(), frame.getHeight());
                Canvas rc = bubbleBlurNode.beginRecording();
                rc.drawBitmap(frame, 0, 0, null);
                bubbleBlurNode.endRecording();
                Canvas outC = new Canvas(bubbleBlurredFrame);
                outC.drawColor(0xFF101828);
                outC.drawRenderNode(bubbleBlurNode);
            } catch (Throwable t) {
                return null;
            }
        }
        return bubbleBlurredFrame;
    }

    /** Draws a true frosted LiquidGlass bubble: blurred wallpaper tint + glass veil + bright top refraction rim. */
    public static void drawGlassBubble(org.telegram.ui.ActionBar.MessageDrawable md, Canvas canvas, boolean out, boolean selected, float cellAlpha) {
        float a = Math.max(0f, Math.min(1f, cellAlpha));
        if (a <= 0.01f) return;

        android.graphics.Rect b = md.getBounds();
        LiquidWallpaperView wv = LiquidWallpaperEngine.get().getActiveWallpaperView();
        android.graphics.Bitmap frame = LiquidWallpaperEngine.get().getCaptureBitmapSnapshot();
        boolean drewFrosted = false;

        if (b.width() > 4 && b.height() > 4 && wv != null && wv.getWidth() > 0 && wv.getHeight() > 0) {
            try {
                android.graphics.Bitmap blurred = getBubbleBlurredFrame(frame);
                if (blurred != null && !blurred.isRecycled()) {
                    if (bubbleShader == null || bubbleShaderBitmap != blurred) {
                        bubbleShader = new android.graphics.BitmapShader(blurred, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
                        bubbleShaderBitmap = blurred;
                    }
                    // localMatrix maps bitmap -> draw coords: scale bitmap to bubble rect and place at (b.left, b.top)
                    bubbleShaderMat.setScale(b.width() / (float) blurred.getWidth(), b.height() / (float) blurred.getHeight());
                    bubbleShaderMat.postTranslate(b.left, b.top);
                    bubbleShader.setLocalMatrix(bubbleShaderMat);
                    glassBubbleBasePaint.setStyle(android.graphics.Paint.Style.FILL);
                    glassBubbleBasePaint.setAlpha(255);
                    glassBubbleBasePaint.setColorFilter(null);
                    glassBubbleBasePaint.setShader(bubbleShader);
                    md.draw(canvas, glassBubbleBasePaint);
                    glassBubbleBasePaint.setShader(null);
                    drewFrosted = true;
                }
            } catch (Throwable ignored) {
                glassBubbleBasePaint.setShader(null);
            }
        }

        // Soft dark/bright glass veil (moderate transparency so it reads as glass, not solid paint)
        glassBubbleVeilPaint.setStyle(android.graphics.Paint.Style.FILL);
        glassBubbleVeilPaint.setShader(null);
        boolean darkTheme = Theme.isCurrentThemeDark();
        int veilColor = darkTheme ? 0xFF0B1322 : 0xFFF2F6FF;
        float veilA = drewFrosted ? (out ? 0.28f : 0.34f) : (out ? 0.44f : 0.50f);
        glassBubbleVeilPaint.setColor(ColorUtils.setAlphaComponent(veilColor, Math.round(veilA * a * 255f)));
        md.draw(canvas, glassBubbleVeilPaint);

        // Subtle accent glass tint (own messages a bit warmer/more accentuated, incoming also lightly tinted by glass accent)
        int accent = LiquidGramConfig.get().getAccentColor();
        glassBubbleTintPaint.setStyle(android.graphics.Paint.Style.FILL);
        glassBubbleTintPaint.setShader(null);
        float tintA = out ? (selected ? 0.26f : 0.18f) : (selected ? 0.18f : 0.07f);
        glassBubbleTintPaint.setColor(ColorUtils.setAlphaComponent(accent, Math.round(tintA * a * 255f)));
        md.draw(canvas, glassBubbleTintPaint);

        // Top refraction rim: LinearGradient from bright top edge to faint bottom edge
        glassBubbleStrokePaint.setStyle(android.graphics.Paint.Style.STROKE);
        glassBubbleStrokePaint.setStrokeWidth(AndroidUtilities.dp(1.15f));
        int topAlpha = selected ? 0x99 : 0x70;
        int botAlpha = selected ? 0x44 : 0x28;
        int topCol = ColorUtils.setAlphaComponent(darkTheme ? 0xFFFFFFFF : 0xFFFFFFFF, Math.round(topAlpha / 255f * a * 255f));
        int botCol = ColorUtils.setAlphaComponent(darkTheme ? 0xFFFFFFFF : accent, Math.round(botAlpha / 255f * a * 255f));
        try {
            android.graphics.LinearGradient lg = new android.graphics.LinearGradient(
                    0, b.top, 0, b.bottom, topCol, botCol, android.graphics.Shader.TileMode.CLAMP);
            glassBubbleStrokePaint.setColor(0xFFFFFFFF);
            glassBubbleStrokePaint.setShader(lg);
            md.draw(canvas, glassBubbleStrokePaint);
            glassBubbleStrokePaint.setShader(null);
        } catch (Throwable t) {
            glassBubbleStrokePaint.setShader(null);
            glassBubbleStrokePaint.setColor(ColorUtils.setAlphaComponent(0xFFFFFFFF, Math.round(0.32f * a * 255f)));
            md.draw(canvas, glassBubbleStrokePaint);
        }
    }

    private static volatile boolean drawingGlassBubble;
    public static boolean isDrawingGlassBubble() { return drawingGlassBubble; }

    private static final android.graphics.Paint glassBubbleFallbackPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    public static void drawGlassBubbleSafe(org.telegram.ui.ActionBar.MessageDrawable md, Canvas canvas, boolean out, boolean selected, float cellAlpha) {
        try {
            drawingGlassBubble = true;
            drawGlassBubble(md, canvas, out, selected, cellAlpha);
        } catch (Throwable t) {
            try {
                glassBubbleFallbackPaint.setStyle(android.graphics.Paint.Style.FILL);
                glassBubbleFallbackPaint.setShader(null);
                glassBubbleFallbackPaint.setColor(ColorUtils.setAlphaComponent(out ? 0xFF2A1E4A : 0xFF121B2B, Math.round(0.62f * 255f * Math.max(0f, Math.min(1f, cellAlpha)))));
                md.draw(canvas, glassBubbleFallbackPaint);
            } catch (Throwable ignored) {
            }
        } finally {
            drawingGlassBubble = false;
        }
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
            final int saveCount = canvas.save();
            try {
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
                        glassSrcRect.set(sx1, sy1, sx2, sy2);
                        canvas.drawBitmap(frame, glassSrcRect, clip,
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
            } finally {
                canvas.restoreToCount(saveCount);
            }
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
