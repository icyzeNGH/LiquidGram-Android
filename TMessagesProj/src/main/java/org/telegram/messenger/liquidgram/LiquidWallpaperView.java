package org.telegram.messenger.liquidgram;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;

/**
 * The single live wallpaper surface hosted at the bottom of the root ActionBarLayout.
 * Supports looping muted video (MP4/WebM) via TextureView+MediaPlayer, animated GIF/WebP
 * via ImageDecoder, and built-in procedural aurora presets.
 */
public class LiquidWallpaperView extends FrameLayout {

    private final TextureView textureView;
    private Surface videoSurface;
    private MediaPlayer mediaPlayer;
    private boolean playerPrepared;
    private String currentVideoSource;

    private Drawable gifDrawable;
    private AnimatedImageDrawable animatedGif;
    private int decodeGeneration;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean tickerRunning;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tickerRunning = false;
            try {
                if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) {
                    return;
                }
                if (!LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
                    return;
                }
                LiquidWallpaperEngine.get().tickFrame(LiquidWallpaperView.this);
                // TextureView updates its hardware layer directly for video; full-view invalidate would
                // force a redundant full-screen redraw of the hierarchy 60 times a second.
                if (!"video".equals(LiquidGramConfig.get().getWallpaperType())) {
                    invalidate();
                }
            } catch (Throwable e) {
                FileLog.e("LiquidGram: wallpaper tick failed", e);
            }
            scheduleTick();
        }
    };

    public LiquidWallpaperView(android.content.Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        textureView = new TextureView(context);
        addView(textureView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture surface, int width, int height) {
                releaseVideoSurface();
                videoSurface = new Surface(surface);
                if ("video".equals(LiquidGramConfig.get().getWallpaperType()) && isShown()) {
                    startVideoPlayer();
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture surface, int width, int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture surface) {
                stopVideoPlayer();
                releaseVideoSurface();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture surface) {
            }
        });
    }

    public void refreshFromConfig() {
        LiquidGramConfig cfg = LiquidGramConfig.get();
        boolean enabled = cfg.isLiveWallpaperEverywhere();
        setVisibility(enabled ? VISIBLE : GONE);
        if (!enabled) {
            stopTicker();
            stopVideoPlayer();
            return;
        }

        String type = cfg.getWallpaperType();
        if ("video".equals(type)) {
            gifDrawable = null;
            animatedGif = null;
            textureView.setVisibility(VISIBLE);
            String resolved = LiquidBuiltInWallpapers.resolvePlaybackSource(cfg.getWallpaperUri());
            if (textureView.isAvailable() && resolved != null && !resolved.isEmpty()) {
                if (videoSurface == null && textureView.getSurfaceTexture() != null) {
                    videoSurface = new Surface(textureView.getSurfaceTexture());
                }
                if (mediaPlayer == null || !resolved.equals(currentVideoSource)) {
                    startVideoPlayer();
                } else {
                    resumeVideoIfNeeded();
                }
            }
        } else if ("gif".equals(type)) {
            stopVideoPlayer();
            textureView.setVisibility(GONE);
            if (gifDrawable == null || !cfg.getWallpaperUri().equals(textureView.getTag())) {
                loadGif(cfg.getWallpaperUri());
            } else if (animatedGif != null && !animatedGif.isRunning()) {
                try { animatedGif.start(); } catch (Throwable ignored) { }
            }
        } else {
            stopVideoPlayer();
            textureView.setVisibility(GONE);
            gifDrawable = null;
            animatedGif = null;
        }
        invalidate();
        scheduleTick();
        startWatchdog();
    }

    private void startVideoPlayer() {
        String uriStr = LiquidGramConfig.get().getWallpaperUri();
        if (uriStr.isEmpty()) {
            return;
        }
        if (!textureView.isAvailable() && videoSurface == null) {
            return;
        }
        String resolvedSource = LiquidBuiltInWallpapers.resolvePlaybackSource(uriStr);
        if (resolvedSource == null || resolvedSource.isEmpty()) return;
        stopVideoPlayer();
        currentVideoSource = resolvedSource;
        try {
            final MediaPlayer mp = new MediaPlayer();
            if (resolvedSource.startsWith("/")) {
                mp.setDataSource(resolvedSource);
            } else {
                mp.setDataSource(getContext(), Uri.parse(resolvedSource));
            }
            if (videoSurface != null) {
                mp.setSurface(videoSurface);
            } else if (textureView.getSurfaceTexture() != null) {
                mp.setSurface(new Surface(textureView.getSurfaceTexture()));
            } else {
                mp.release();
                return;
            }
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            try {
                mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            } catch (Throwable ignored) {
            }
            mp.setOnPreparedListener(p -> {
                playerPrepared = true;
                try {
                    p.start();
                } catch (Throwable ignored) {
                }
            });
            mp.setOnCompletionListener(p -> {
                // Extra safety net next to setLooping(true): never stay on the last frame.
                try {
                    if (p != null && !p.isPlaying()) {
                        p.seekTo(0);
                        p.start();
                    }
                } catch (Throwable ignored) {
                    scheduleVideoRestart();
                }
            });
            mp.setOnErrorListener((p, what, extra) -> {
                FileLog.e("LiquidGram: wallpaper video error what=" + what + " extra=" + extra);
                scheduleVideoRestart();
                return true;
            });
            mediaPlayer = mp;
            mp.prepareAsync();
        } catch (Throwable e) {
            FileLog.e("LiquidGram: failed to start wallpaper video", e);
            stopVideoPlayer();
        }
    }

    private void resumeVideoIfNeeded() {
        try {
            if ("video".equals(LiquidGramConfig.get().getWallpaperType()) && LiquidGramConfig.get().isLiveWallpaperEverywhere()
                    && mediaPlayer != null && playerPrepared && !mediaPlayer.isPlaying()) {
                mediaPlayer.start();
            }
        } catch (Throwable ignored) {
            scheduleVideoRestart();
        }
    }

    private Runnable restartRunnable;

    private void scheduleVideoRestart() {
        handler.removeCallbacks(restartRunnableSafe());
        handler.postDelayed(restartRunnableSafe(), 800L);
    }

    private Runnable restartRunnableSafe() {
        if (restartRunnable == null) {
            restartRunnable = () -> {
                if (isAttachedToWindow() && getWindowVisibility() == VISIBLE
                        && LiquidGramConfig.get().isLiveWallpaperEverywhere()
                        && "video".equals(LiquidGramConfig.get().getWallpaperType())) {
                    startVideoPlayer();
                }
            };
        }
        return restartRunnable;
    }

    private long lastSeenPosition = -1;
    private int stalledTicks = 0;

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            try {
                if (isAttachedToWindow() && getWindowVisibility() == VISIBLE
                        && LiquidGramConfig.get().isLiveWallpaperEverywhere()
                        && "video".equals(LiquidGramConfig.get().getWallpaperType())) {
                    if (textureView.getVisibility() != VISIBLE) textureView.setVisibility(VISIBLE);
                    if (mediaPlayer == null) {
                        if (textureView.isAvailable()) startVideoPlayer();
                    } else if (playerPrepared) {
                        if (!mediaPlayer.isPlaying()) {
                            mediaPlayer.start();
                        } else {
                            int pos = mediaPlayer.getCurrentPosition();
                            if (pos == lastSeenPosition) {
                                stalledTicks++;
                                if (stalledTicks >= 4) { // ~6s stuck on same frame -> restart decoder
                                    stalledTicks = 0;
                                    startVideoPlayer();
                                    return;
                                }
                            } else {
                                stalledTicks = 0;
                                lastSeenPosition = pos;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 1500L);
        }
    };

    private void startWatchdog() {
        handler.removeCallbacks(watchdog);
        handler.postDelayed(watchdog, 1500L);
    }

    private void stopVideoPlayer() {
        playerPrepared = false;
        currentVideoSource = null;
        if (mediaPlayer != null) {
            try {
                mediaPlayer.reset();
                mediaPlayer.release();
            } catch (Throwable ignored) {
            }
            mediaPlayer = null;
        }
    }

    private void releaseVideoSurface() {
        if (videoSurface != null) {
            try {
                videoSurface.release();
            } catch (Throwable ignored) {
            }
            videoSurface = null;
        }
    }

    private void loadGif(final String uriStr) {
        if (uriStr == null || uriStr.isEmpty() || Build.VERSION.SDK_INT < 28) {
            return;
        }
        final int gen = ++decodeGeneration;
        final ContentResolver resolver = getContext().getContentResolver();
        new Thread(() -> {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(resolver, Uri.parse(uriStr));
                final Drawable drawable = ImageDecoder.decodeDrawable(source);
                post(() -> {
                    if (gen != decodeGeneration || !isAttachedToWindow()) {
                        return;
                    }
                    gifDrawable = drawable;
                    textureView.setTag(uriStr);
                    if (drawable instanceof AnimatedImageDrawable) {
                        animatedGif = (AnimatedImageDrawable) drawable;
                        animatedGif.start();
                    }
                    layoutGifBounds();
                    invalidate();
                });
            } catch (Throwable e) {
                FileLog.e("LiquidGram: GIF decode failed", e);
            }
        }).start();
    }

    private void layoutGifBounds() {
        if (gifDrawable == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        int iw = gifDrawable.getIntrinsicWidth();
        int ih = gifDrawable.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            gifDrawable.setBounds(0, 0, getWidth(), getHeight());
            return;
        }
        float scale = Math.max((float) getWidth() / iw, (float) getHeight() / ih);
        int dw = Math.round(iw * scale);
        int dh = Math.round(ih * scale);
        int left = (getWidth() - dw) / 2;
        int top = (getHeight() - dh) / 2;
        gifDrawable.setBounds(left, top, left + dw, top + dh);
    }

    public boolean drawGifDirect(Canvas canvas, float l, float t, float w, float h) {
        if (gifDrawable == null || w <= 0 || h <= 0) {
            return false;
        }
        layoutGifBounds();
        gifDrawable.draw(canvas);
        return true;
    }

    public void renderGifToBitmap(Bitmap target) {
        if (gifDrawable == null || target == null) {
            return;
        }
        try {
            Canvas c = new Canvas(target);
            int saved = c.save();
            float sx = (float) target.getWidth() / Math.max(1, getWidth());
            float sy = (float) target.getHeight() / Math.max(1, getHeight());
            c.scale(sx, sy);
            gifDrawable.draw(c);
            c.restoreToCount(saved);
        } catch (Throwable ignored) {
        }
    }

    public void updateCaptureBitmap(Bitmap target) {
        if (!textureView.isAvailable() || target == null) {
            return;
        }
        try {
            textureView.getBitmap(target);
        } catch (Throwable ignored) {
        }
    }

    private void scheduleTick() {
        if (!tickerRunning && isAttachedToWindow()) {
            tickerRunning = true;
            handler.postDelayed(ticker, Math.max(8L, 1000L / Math.max(10, LiquidGramConfig.get().getWallpaperFps())));
        }
    }

    private void stopTicker() {
        handler.removeCallbacks(ticker);
        tickerRunning = false;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutGifBounds();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        try {
            LiquidGramConfig cfg = LiquidGramConfig.get();
            if (!cfg.isLiveWallpaperEverywhere() || getWidth() <= 0 || getHeight() <= 0) {
                return;
            }
            String type = cfg.getWallpaperType();
            if ("video".equals(type)) {
                super.dispatchDraw(canvas);
                LiquidWallpaperEngine.get().drawScrim(canvas, 0, 0, getWidth(), getHeight());
            } else if ("gif".equals(type)) {
                boolean drawn = false;
                try {
                    drawn = gifDrawable != null && drawGifDirect(canvas, 0, 0, getWidth(), getHeight());
                } catch (Throwable e) {
                    FileLog.e("LiquidGram: GIF draw failed", e);
                }
                if (!drawn) {
                    LiquidWallpaperEngine.get().drawPresetAligned(canvas, getWidth(), getHeight(), this);
                }
                LiquidWallpaperEngine.get().drawScrim(canvas, 0, 0, getWidth(), getHeight());
            } else {
                LiquidWallpaperEngine.get().drawPresetAligned(canvas, getWidth(), getHeight(), this);
                LiquidWallpaperEngine.get().drawScrim(canvas, 0, 0, getWidth(), getHeight());
            }
        } catch (Throwable e) {
            FileLog.e("LiquidGram: wallpaper draw failed", e);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        LiquidGlassBridge.ensureDefaultAccent();
        LiquidWallpaperEngine.get().registerWallpaperView(this);
        LiquidGramConfig.get().addListener(configListener);
        LiquidGramConfig.get().applySignatureWallpaperOnce();
        refreshFromConfig();
    }

    @Override
    protected void onDetachedFromWindow() {
        LiquidGramConfig.get().removeListener(configListener);
        LiquidWallpaperEngine.get().unregisterWallpaperView(this);
        stopTicker();
        handler.removeCallbacks(watchdog);
        handler.removeCallbacks(restartRunnableSafe());
        stopVideoPlayer();
        releaseVideoSurface();
        super.onDetachedFromWindow();
    }

    private final Runnable configListener = this::refreshFromConfig;

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus && getWindowVisibility() == VISIBLE) {
            resumeVideoIfNeeded();
        }
    }

    @Override
    public void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            refreshFromConfig();
            resumeVideoIfNeeded();
            startWatchdog();
        } else {
            stopTicker();
            if (mediaPlayer != null && playerPrepared) {
                try {
                    mediaPlayer.pause();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
