package org.telegram.messenger.liquidgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import org.telegram.ui.Components.SectionsScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;
import java.util.Set;

/**
 * LiquidGram settings built with plain Android ScrollView + LinearLayout cards (NO RecyclerListView),
 * so every switch, button, chip and slider receives native Android click/touch events directly.
 */
public class LiquidGramSettingsActivity extends BaseFragment {

    private static final int REQ_VIDEO = 7421;
    private static final int REQ_GIF = 7422;

    private FrameLayout rootView;
    private SectionsScrollView scrollView;
    private LinearLayout content;

    private final Set<String> collapsed = new HashSet<>();
    private final Set<String> headerKeys = new HashSet<>();
    private final String[] sectionOrder = {"ghost", "glass", "wall", "theme", "extera", "update"};
    private final String[] sectionNames = {"Призрак", "Стекло", "Обои", "Тема", "Extera", "Обновл."};

    private static final int[] ACCENT_PRESETS = {
            0xFF9B72F2, 0xFF6C63FF, 0xFF3D8BEB, 0xFF2BB5A0,
            0xFF55CA47, 0xFFF5A623, 0xFFEF5350, 0xFFE040FB
    };
    private static final String[] COLOR_THEME_NAMES = {"Фиолет", "Океан", "Изумруд", "Закат", "Роза", "Неон"};
    private static final int[] COLOR_THEME_ACCENTS = {0xFF9B72F2, 0xFF3D8BEB, 0xFF2BB5A0, 0xFFF5A623, 0xFFE040FB, 0xFFEF5350};
    private static final int[] COLOR_THEME_PRESETS = {0, 4, 1, 3, 5, 2};
    private static final int[] FPS_VALUES = {30, 60, 90, 120};

    private final String sectionKey;

    public LiquidGramSettingsActivity() {
        this(null);
    }

    public LiquidGramSettingsActivity(String sectionKey) {
        this.sectionKey = sectionKey;
    }

    private static String sectionTitleFor(String key) {
        if ("ghost".equals(key)) return "Режим призрака";
        if ("glass".equals(key)) return "LiquidGlass";
        if ("wall".equals(key)) return "Живые обои";
        if ("theme".equals(key)) return "Тема и акцент";
        if ("extera".equals(key)) return "Функции клиента";
        if ("update".equals(key)) return "Обновления";
        return "LiquidGram";
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected SectionsScrollView getScrollViewForSimpleGlass() {
        return scrollView;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(false);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(sectionTitleFor(sectionKey));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        rootView = new FrameLayout(context);
        fragmentView = rootView;
        if (LiquidGramConfig.get().isLiveWallpaperEverywhere()) {
            rootView.setBackground(new android.graphics.drawable.Drawable() {
                @Override public void draw(android.graphics.Canvas canvas) {
                    try { LiquidWallpaperEngine.get().drawWallpaperForCapture(canvas, rootView); } catch (Throwable ignored) {}
                }
                @Override public void setAlpha(int alpha) {}
                @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) {}
                @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            });
        }

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(4), dp(12), dp(16));
        scrollView = new SectionsScrollView(context, content, resourceProvider);
        scrollView.setDrawBackground(false);
        scrollView.setBackgroundColor(Color.TRANSPARENT);
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        scrollView.addView(content, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rootView.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        buildContent();
        return rootView;
    }

    private static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(24);
    }

    private boolean animateSectionsNext = true;
    private final Runnable delayedRebuild = this::rebuildContent;

    private void scheduleRebuildAfterToggle() {
        if (content != null) {
            content.removeCallbacks(delayedRebuild);
            content.postDelayed(delayedRebuild, 260L);
        }
    }

    private void rebuildContent() {
        if (content == null || scrollView == null) return;
        final int y = scrollView.getScrollY();
        buildContent();
        scrollView.post(() -> {
            if (scrollView != null) scrollView.scrollTo(0, y);
        });
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if ((requestCode == REQ_VIDEO || requestCode == REQ_GIF) && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            try {
                ApplicationLoader.applicationContext.getContentResolver()
                        .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            if (requestCode == REQ_VIDEO) LiquidGramConfig.get().setWallpaperVideo(uri.toString());
            else LiquidGramConfig.get().setWallpaperGif(uri.toString());
            LiquidGramConfig.get().setLiveWallpaperEverywhere(true);
            LiquidWallpaperEngine.get().refreshAllWallpaperViews();
            LiquidThemeAdapter.onWallpaperApplied(null);
            rebuildContent();
        }
    }

    private void buildContent() {
        content.removeAllViews();
        headerKeys.clear();
        if (sectionKey == null) {
            buildHomeSectionButtons();
            animateSectionsNext = false;
            return;
        }

        // 1. Ghost Mode
        LinearLayout ghost = section("ghost", "РЕЖИМ ПРИЗРАКА");
        if (ghost != null) {
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            addSwitch(ghost, "Режим призрака",
                    "Без галочек прочтения, «печатает…» и онлайна" + (LiquidGhostMode.isEnabled() ? " · скрыто за сессию: " + LiquidGhostMode.getSessionBlockedCount() : ""),
                    LiquidGhostMode.isEnabled(), true, () -> LiquidGhostMode.setEnabled(!LiquidGhostMode.isEnabled()));
            boolean gm = LiquidGhostMode.isEnabled();
            addSwitch(ghost, "Не отмечать прочитанным", "Собеседник не видит галочки прочтения", LiquidGhostMode.isBlockRead(), gm, () -> LiquidGhostMode.setOption("ghost_block_read", !LiquidGhostMode.isBlockRead()));
            addSwitch(ghost, "Не показывать «печатает…»", "Статус набора текста скрыт", LiquidGhostMode.isBlockTyping(), gm, () -> LiquidGhostMode.setOption("ghost_block_typing", !LiquidGhostMode.isBlockTyping()));
            addSwitch(ghost, "Скрывать онлайн", "Не передавать ваш статус онлайн", LiquidGhostMode.isBlockOnline(), gm, () -> LiquidGhostMode.setOption("ghost_block_online", !LiquidGhostMode.isBlockOnline()));
            addSwitch(ghost, "Анонимные истории", "Не отмечать истории просмотренными", LiquidGhostMode.isBlockStories(), gm, () -> LiquidGhostMode.setOption("ghost_block_stories", !LiquidGhostMode.isBlockStories()));
        }

        // 2. Full LiquidGlass
        LinearLayout glass = section("glass", "ПОЛНЫЙ LIQUIDGLASS");
        if (glass != null) {
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            addSwitch(glass, "Полный LiquidGlass", "Линза, блюр и преломление поверх живых обоев", cfg.isFullGlass(), true, () -> {
                cfg.setFullGlass(!cfg.isFullGlass());
                LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, cfg.isFullGlass());
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, cfg.isFullGlass());
                Theme.refreshThemeColors();
            });
            addSlider(glass, "Прозрачность стекла", 10f, 80f, cfg.getGlassTintAlpha() * 100f, "%", false, v -> cfg.setGlassTintAlpha(v / 100f));
            addSlider(glass, "Плотность карточек", 15f, 85f, cfg.getRowAlphaIdle() * 100f, "%", false, v -> cfg.setRowAlphaIdle(v / 100f));
            addSlider(glass, "Прозрачность стекла пузырей", 6f, 55f, cfg.getBubbleGlassAlpha() * 100f, "%", false, v -> cfg.setBubbleGlassAlpha(v / 100f));
        }

        // 3. Live wallpapers — PC-style grid + random / classic / fps
        LinearLayout wall = section("wall", "СТАНДАРТНЫЕ ЖИВЫЕ ОБОИ LIQUIDGRAM");
        if (wall != null) {
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            TextView hint = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
            hint.setText("Нажми на превью — обои включатся сразу. Обои с цветной точкой (✦) меняют акцент и пузыри под себя.");
            hint.setPadding(dp(6), dp(2), dp(6), dp(6));
            wall.addView(hint);

            addWallpaperGrid(wall);

            LinearLayout btnRow = new LinearLayout(getContext());
            TextView rnd = pillButton("Случайно", 13f, false);
            rnd.setOnClickListener(v -> {
                LiquidBuiltInWallpapers.applyInstant(LiquidBuiltInWallpapers.randomItem());
                rebuildContent();
            });
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp1.setMargins(dp(4), dp(6), dp(4), dp(4));
            btnRow.addView(rnd, lp1);

            boolean liveOn = cfg.isLiveWallpaperEverywhere();
            TextView classic = pillButton("Классический фон (" + (liveOn ? "выкл" : "вкл") + ")", 12.5f, !liveOn);
            classic.setOnClickListener(v -> {
                boolean newOn = !cfg.isLiveWallpaperEverywhere();
                cfg.setLiveWallpaperEverywhere(newOn);
                Theme.refreshThemeColors();
                LiquidWallpaperEngine.get().refreshAllWallpaperViews();
                rebuildContent();
            });
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(40), 1.35f);
            lp2.setMargins(dp(4), dp(6), dp(4), dp(4));
            btnRow.addView(classic, lp2);
            wall.addView(btnRow);

            addSwitch(wall, "Живые обои на всех экранах", "Сквозь LiquidGlass и панели интерфейса", cfg.isLiveWallpaperEverywhere(), true, () -> {
                cfg.setLiveWallpaperEverywhere(!cfg.isLiveWallpaperEverywhere());
                Theme.refreshThemeColors();
            });
            addSwitch(wall, "Живые обои в чатах", "И под стеклянной панелью ввода", cfg.isLiveWallpaperInChats(), true, () -> {
                cfg.setLiveWallpaperInChats(!cfg.isLiveWallpaperInChats());
                Theme.refreshThemeColors();
            });

            TextView fpsLabel = makeText(getContext(), 13f, Theme.key_windowBackgroundWhiteBlackText, false);
            fpsLabel.setText("Плавность живого стекла: " + cfg.getWallpaperFps() + " FPS");
            fpsLabel.setPadding(dp(6), dp(10), dp(6), dp(4));
            wall.addView(fpsLabel);

            LinearLayout fpsRow = new LinearLayout(getContext());
            for (int f : FPS_VALUES) {
                final int fps = f;
                boolean sel = cfg.getWallpaperFps() == fps;
                TextView p = pillButton(fps + " fps", 11.5f, sel);
                p.setOnClickListener(v -> {
                    cfg.setWallpaperFps(fps);
                    rebuildContent();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                fpsRow.addView(p, lp);
            }
            wall.addView(fpsRow);

            addAction(wall, "Выбрать своё видео (MP4 / WebM)", "Файл с телефона, повтор по кругу без звука", null, () -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("video/*");
                    startActivityForResult(Intent.createChooser(intent, "Видео для живых обоев"), REQ_VIDEO);
                } catch (Throwable ignored) {
                }
            });
            addAction(wall, "Выбрать GIF / WebP", "Анимированная картинка на весь экран", null, () -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("image/*");
                    startActivityForResult(Intent.createChooser(intent, "GIF для живых обоев"), REQ_GIF);
                } catch (Throwable ignored) {
                }
            });
            addSlider(wall, "Затемнение поверх обоев (0 = без затемнения)", 0f, 70f, cfg.getWallpaperDim() * 100f, "%", false, v -> {
                cfg.setWallpaperDim(v / 100f);
                LiquidWallpaperEngine.get().refreshAllWallpaperViews();
            });
        }

        // 4. Theme & accent (adaptive + accent cards like LiquidGram picker)
        LinearLayout theme = section("theme", "ТЕМА, АКЦЕНТ И ЦВЕТ ПОД ОБОИ");
        if (theme != null) {
            String cur = currentThemeMode();
            addAction(theme, "LiquidGlass · тёмная", "Тёмная основа + стекло и живые обои", "glass_dark".equals(cur) ? "✓" : null, () -> applyThemeMode("glass_dark"));
            addAction(theme, "LiquidGlass · светлая", "Светлая основа + стекло и живые обои", "glass_light".equals(cur) ? "✓" : null, () -> applyThemeMode("glass_light"));
            addAction(theme, "Обычная тёмная тема", "Без стекла", "dark".equals(cur) ? "✓" : null, () -> applyThemeMode("dark"));
            addAction(theme, "Ночь AMOLED", "Чёрная тема без стекла", null, () -> applyThemeMode("night"));

            addSwitch(theme, "Автоцвет темы под обои", "Пузыри и акцент зависят от фона: на тёмных светлеют, на светлых темнеют",
                    LiquidThemeAdapter.isAutoThemeEnabled(), true, () -> LiquidThemeAdapter.setAutoThemeEnabled(!LiquidThemeAdapter.isAutoThemeEnabled()));
            addSwitch(theme, "Градиентные фоны профилей", "Цветные шапки профилей", LiquidGramConfig.get().isProfileGradients(), true, () -> LiquidGramConfig.get().setProfileGradients(!LiquidGramConfig.get().isProfileGradients()));

            TextView acLabel = makeText(getContext(), 13.5f, Theme.key_windowBackgroundWhiteBlackText, true);
            acLabel.setText("Настройка акцента");
            acLabel.setPadding(dp(6), dp(10), dp(6), dp(4));
            theme.addView(acLabel);
            addAccentCards(theme);
            TextView acLabel2 = makeText(getContext(), 13.5f, Theme.key_windowBackgroundWhiteBlackText, true);
            acLabel2.setText("Карточки стилей и акцентов");
            acLabel2.setPadding(dp(6), dp(12), dp(6), dp(4));
            theme.addView(acLabel2);
            addStyledAccentCards(theme);
        }

        // 5. ExteraGram settings — fully moved inside LiquidGram settings
        LinearLayout extera = section("extera", "ФУНКЦИИ КЛИЕНТА");
        if (extera != null) {
            addSwitch(extera, "Шпион: сохранять удалённые", "Собеседник удаляет — сообщение остаётся у тебя в чате (и при очистке истории)",
                    LiquidSpy.isAntiDeleteEnabled(), true, () -> LiquidSpy.setAntiDeleteEnabled(!LiquidSpy.isAntiDeleteEnabled()));
            addSwitch(extera, "Уведомлять о сохранении", "Показывать всплывающую плашку, когда шпион сохранил удалённое",
                    LiquidSpy.isNotifyEnabled(), true, () -> LiquidSpy.setNotifyEnabled(!LiquidSpy.isNotifyEnabled()));
            addAction(extera, "Журнал шпиона", "Перехваченных за сессию: " + LiquidSpy.getSessionSaved() + " сообщений", "›", this::showSpyLog);

            addSwitch(extera, "Режим призрака", "Скрыть галочки прочтения, «печатает…» и онлайн",
                    LiquidGhostMode.isEnabled(), true, () -> LiquidGhostMode.setEnabled(!LiquidGhostMode.isEnabled()));
            addSwitch(extera, "Не отмечать прочитанным", "Опция режима призрака", LiquidGhostMode.isBlockRead(), LiquidGhostMode.isEnabled(), () -> LiquidGhostMode.setOption("ghost_block_read", !LiquidGhostMode.isBlockRead()));
            addSwitch(extera, "Не показывать «печатает…»", "Опция режима призрака", LiquidGhostMode.isBlockTyping(), LiquidGhostMode.isEnabled(), () -> LiquidGhostMode.setOption("ghost_block_typing", !LiquidGhostMode.isBlockTyping()));
            addSwitch(extera, "Скрывать онлайн", "Опция режима призрака", LiquidGhostMode.isBlockOnline(), LiquidGhostMode.isEnabled(), () -> LiquidGhostMode.setOption("ghost_block_online", !LiquidGhostMode.isBlockOnline()));

            addSwitch(extera, "Полный LiquidGlass", "Стеклянные панели и пузыри поверх живых обоев", cfgEx().isFullGlass(), true, () -> {
                cfgEx().setFullGlass(!cfgEx().isFullGlass());
                LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, cfgEx().isFullGlass());
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, cfgEx().isFullGlass());
                Theme.refreshThemeColors();
            });
            addSwitch(extera, "Живые обои на всех экранах", "Мгновенный переключатель фонов", cfgEx().isLiveWallpaperEverywhere(), true, () -> {
                cfgEx().setLiveWallpaperEverywhere(!cfgEx().isLiveWallpaperEverywhere());
                Theme.refreshThemeColors();
                LiquidWallpaperEngine.get().refreshAllWallpaperViews();
            });
            addSwitch(extera, "Ночной режим", Theme.isCurrentThemeDark() ? "Включён — нажми для дневной темы" : "Выключен — нажми для тёмной темы",
                    Theme.isCurrentThemeDark(), true, () -> toggleDayNightNow());
        }

        // 6. Updates & done
        LinearLayout upd = section("update", "ОБНОВЛЕНИЯ И О ПРОЕКТЕ");
        if (upd != null) {
            addAction(upd, "Проверить обновления", "Релизы GitHub: icyzeNGH/LiquidGram-Android", BuildConfig.VERSION_NAME, () -> LiquidGramUpdater.checkForUpdate(getParentActivity(), true));
            addSwitch(upd, "Автопроверка обновлений", "Проверять GitHub автоматически", LiquidGramUpdater.isAutoCheckEnabled(), true, () -> LiquidGramUpdater.setAutoCheckEnabled(!LiquidGramUpdater.isAutoCheckEnabled()));
            addSwitch(upd, "Автоскачивание обновлений", "Скачивать APK в фоне и предлагать установку", LiquidGramUpdater.isAutoDownloadEnabled(), true, () -> LiquidGramUpdater.setAutoDownloadEnabled(!LiquidGramUpdater.isAutoDownloadEnabled()));
            addAction(upd, "Репозиторий на GitHub", "github.com/icyzeNGH/LiquidGram-Android", null, () -> {
                try {
                    getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/icyzeNGH/LiquidGram-Android")));
                } catch (Throwable ignored) {
                }
            });
        }

        animateSectionsNext = false;
        TextView done = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
        done.setText("LiquidGram " + BuildConfig.VERSION_NAME);
        done.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        dlp.setMargins(0, dp(6), 0, dp(12));
        content.addView(done, dlp);
    }

    private void jumpToSection(int idx) {
        if (scrollView == null || idx < 0 || idx >= sectionOrder.length) return;
        String key = sectionOrder[idx];
        if (collapsed.contains(key)) {
            collapsed.remove(key);
            rebuildContent();
            scrollView.postDelayed(() -> doJump(key), 80);
        } else {
            doJump(key);
        }
    }

    private void doJump(String key) {
        if (content == null || scrollView == null) return;
        for (int i = 0; i < content.getChildCount(); i++) {
            View ch = content.getChildAt(i);
            Object tag = ch.getTag();
            if (key.equals(tag)) {
                int top = 0;
                View t = ch;
                while (t != null && t != content) {
                    top += t.getTop();
                    Object p = t.getParent();
                    t = p instanceof View ? (View) p : null;
                }
                scrollView.smoothScrollTo(0, Math.max(0, top - dp(6)));
                return;
            }
        }
    }

    private class GlassBox extends LinearLayout {
        private final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glassBg;

        GlassBox(Context c) {
            super(c);
            setOrientation(LinearLayout.VERTICAL);
            float a = Math.max(0.10f, Math.min(0.32f, LiquidGramConfig.get().getRowAlphaIdle() * 0.8f));
            org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider cp =
                    new org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProviderThemed(resourceProvider, Theme.key_windowBackgroundWhite, a);
            org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable d = getBaseSimpleGlass().factory.create(this, cp);
            d.setRadius(dp(20));
            d.setPadding(0);
            glassBg = d;
            setClipToOutline(true);
        }

        @Override
        protected void dispatchDraw(android.graphics.Canvas canvas) {
            if (glassBg != null) {
                glassBg.setBounds(0, 0, getWidth(), getHeight());
                glassBg.draw(canvas);
            }
            super.dispatchDraw(canvas);
        }
    }

    private LinearLayout section(String key, String title) {
        if (sectionKey != null && !sectionKey.equals(key)) return null;
        TextView header = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteBlueText, true);
        header.setText(title);
        header.setTextColor(LiquidGramConfig.get().getAccentColor());
        header.setPadding(dp(20), dp(10), dp(14), dp(6));
        header.setLetterSpacing(0.05f);
        if (sectionKey == null) content.addView(header);

        LinearLayout box = new GlassBox(getContext());
        box.setTag("tg_section_card");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, sectionKey == null ? 0 : dp(6), 0, dp(12));
        content.addView(box, lp);
        if (animateSectionsNext) {
            int idx = Math.min(7, content.getChildCount() / 2);
            box.setAlpha(0f);
            box.setTranslationY(dp(18));
            box.animate().alpha(1f).translationY(0f).setDuration(340L)
                    .setStartDelay(Math.min(180L, idx * 24L))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        return box;
    }


    private LinearLayout sectionBtnBox() {
        LinearLayout box = new GlassBox(getContext());
        box.setTag("tg_section_card");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(2), 0, dp(12));
        content.addView(box, lp);
        if (animateSectionsNext) {
            int idx = Math.min(8, content.getChildCount());
            box.setAlpha(0f);
            box.setTranslationY(dp(16));
            box.animate().alpha(1f).translationY(0f).setDuration(320L)
                    .setStartDelay(Math.min(160L, idx * 26L))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        return box;
    }

    private void addHomeButton(LinearLayout groupBox, String title, String sub, String value, int iconKind, int iconColor, final String targetKey) {
        LinearLayout row = card(groupBox, true);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        android.widget.ImageView iv = new android.widget.ImageView(getContext());
        iv.setImageDrawable(new GlyphTileDrawable(iconColor, iconKind));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ilp.rightMargin = dp(13);
        row.addView(iv, ilp);

        LinearLayout texts = new LinearLayout(getContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = makeText(getContext(), 15.5f, Theme.key_windowBackgroundWhiteBlackText, true);
        t.setText(title);
        TextView s = makeText(getContext(), 12f, Theme.key_windowBackgroundWhiteGrayText2, false);
        s.setText(sub);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(t);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (value != null && !value.isEmpty()) {
            TextView v = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteBlueText, true);
            v.setText(value);
            v.setTextColor(LiquidGramConfig.get().getAccentColor());
            v.setPadding(dp(6), 0, 0, 0);
            row.addView(v);
        }

        TextView arrow = makeText(getContext(), 22f, Theme.key_windowBackgroundWhiteGrayText2, false);
        arrow.setText("›");
        arrow.setTextColor(LiquidGramConfig.get().getAccentColor());
        arrow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(22), dp(28));
        alp.leftMargin = dp(4);
        row.addView(arrow, alp);

        row.setOnClickListener(v -> {
            try { presentFragment(new LiquidGramSettingsActivity(targetKey)); }
            catch (Throwable err) {
                FileLog.e("LiquidGram: open section failed " + targetKey, err);
                try { Toast.makeText(getContext(), "Не удалось открыть раздел", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
            }
        });
    }

    private void buildHomeSectionButtons() {
        addHomeButton(sectionBtnBox(), "Режим призрака",
                "Скрытие прочтений, набора текста и онлайна",
                LiquidGhostMode.isEnabled() ? "Вкл" : "Выкл", 0, 0xFF8B5CF6, "ghost");
        addHomeButton(sectionBtnBox(), "LiquidGlass и стекло",
                "Линза, преломление, блюр и прозрачность панелей",
                null, 5, 0xFF0EA5E9, "glass");
        addHomeButton(sectionBtnBox(), "Живые обои",
                "Встроенные, свои видео и GIF, обои с акцентом",
                null, 18, 0xFF3B82F6, "wall");
        addHomeButton(sectionBtnBox(), "Тема и акцент",
                "Темы клиента, стилевые карточки акцента и автоцвет",
                null, 28, 0xFFD946EF, "theme");
        addHomeButton(sectionBtnBox(), "Функции клиента",
                "Шпион удалённых, призрак и быстрые переключатели",
                LiquidSpy.isAntiDeleteEnabled() ? "Шпион" : null, 13, 0xFF10B981, "extera");
        addHomeButton(sectionBtnBox(), "Обновления и о проекте",
                "Проверка релизов, автоскачивание и GitHub",
                BuildConfig.VERSION_NAME, 16, 0xFF06B6D4, "update");

        TextView footer = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
        footer.setText("LiquidGram " + BuildConfig.VERSION_NAME);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        flp.setMargins(0, dp(4), 0, dp(12));
        content.addView(footer, flp);
    }

    private static final String[] AC8_TITLES = {"Голубой", "Синий", "Бирюзовый", "Зелёный", "Розовый", "Фиолетовый", "Малиновый", "Янтарный"};
    private static final String[] AC8_SUBS = {"Светлый лазурный", "Глубокий сапфир", "Морская волна", "Изумрудный лес", "Бархатный неон", "Аметист", "Яркий рубин", "Тёплое золото"};
    private static final int[] AC8_COLS = {0xFF4CC3FF, 0xFF4A7DFF, 0xFF2ED3C6, 0xFF3ECF7A, 0xFFF06FB8, 0xFFB78CFF, 0xFFF24E6E, 0xFFF5B544};

    private static int mixHex(int c1, int c2, float amt) {
        int r = Math.round(Color.red(c1) * (1f - amt) + Color.red(c2) * amt);
        int g = Math.round(Color.green(c1) * (1f - amt) + Color.green(c2) * amt);
        int b = Math.round(Color.blue(c1) * (1f - amt) + Color.blue(c2) * amt);
        return Color.rgb(r, g, b);
    }

    private void addAccentCards(LinearLayout box) {
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(LinearLayout.VERTICAL);
        int curAccent = LiquidGramConfig.get().getAccentColor();
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(getContext());
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                int col = AC8_COLS[idx];
                boolean sel = (curAccent & 0xFFFFFF) == (col & 0xFFFFFF);

                LinearLayout card = new LinearLayout(getContext());
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(dp(12), dp(10), dp(12), dp(10));
                int baseCard = mixHex(Theme.getColor(Theme.key_windowBackgroundWhite), col, 0.17f);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(baseCard);
                bg.setCornerRadius(dp(16));
                if (sel) bg.setStroke(dp(2), col);
                else bg.setStroke(dp(1), 0x1AFFFFFF);
                card.setBackground(bg);
                card.setClickable(true);

                // Inner mini preview strip: colored dot + mini toggle pill in accent color
                FrameLayout strip = new FrameLayout(getContext());
                GradientDrawable sbg = new GradientDrawable();
                sbg.setColor(mixHex(baseCard, col, 0.14f));
                sbg.setCornerRadius(dp(10));
                strip.setBackground(sbg);

                LinearLayout rowInner = new LinearLayout(getContext());
                rowInner.setGravity(Gravity.CENTER_VERTICAL);
                View dot = new View(getContext());
                GradientDrawable dg = new GradientDrawable();
                dg.setShape(GradientDrawable.OVAL);
                dg.setColor(col);
                dot.setBackground(dg);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(14), dp(14));
                dlp.rightMargin = dp(16);
                rowInner.addView(dot, dlp);

                FrameLayout pill = new FrameLayout(getContext());
                GradientDrawable pg = new GradientDrawable();
                pg.setColor(col);
                pg.setCornerRadius(dp(10));
                pill.setBackground(pg);
                View knob = new View(getContext());
                GradientDrawable kg = new GradientDrawable();
                kg.setShape(GradientDrawable.OVAL);
                kg.setColor(Color.WHITE);
                knob.setBackground(kg);
                FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(dp(10), dp(10), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
                klp.rightMargin = dp(2);
                pill.addView(knob, klp);
                rowInner.addView(pill, new LinearLayout.LayoutParams(dp(24), dp(14)));
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER);
                strip.addView(rowInner, slp);
                card.addView(strip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

                TextView t = new TextView(getContext());
                t.setText(AC8_TITLES[idx]);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = dp(8);
                card.addView(t, tlp);

                TextView s = new TextView(getContext());
                s.setText(AC8_SUBS[idx]);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                s.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
                s.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp2.topMargin = dp(2);
                card.addView(s, slp2);

                card.setOnClickListener(v -> {
                    LiquidThemeAdapter.setAutoThemeEnabled(false);
                    LiquidGlassBridge.applyAccentColor(col);
                    rebuildContent();
                });

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(card, lp);
            }
            grid.addView(row);
        }
        box.addView(grid);
    }

    private static final String[] ST_TITLES = {"Коралловый", "Индиго", "Аврора", "Кремовый", "Тёмно-фиолетовый", "Чёрно-белый"};
    private static final String[] ST_SUBS = {"Тёплый закат", "Ночной космос", "Северное сияние", "Светлая бумага", "Ночной бархат", "Монохром"};
    private static final int[] ST_ACCENTS = {0xFFFF9E7D, 0xFF9B95FF, 0xFF4CE8C2, 0xFFC46B2D, 0xFFB478FF, 0xFFE6E8F0};
    private static final int[] ST_BGS = {0xFF2B1A12, 0xFF1A1D38, 0xFF0B2624, 0xFFEFE8DA, 0xFF201238, 0xFF161616};
    private static final int[] ST_TEXTS = {0xFFF7ECE4, 0xFFEDEEFF, 0xFFE8FFFA, 0xFF3B2A1B, 0xFFF4EAFF, 0xFFFFFFFF};

    private void addStyledAccentCards(LinearLayout box) {
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(LinearLayout.VERTICAL);
        int curAccent = LiquidGramConfig.get().getAccentColor();
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(getContext());
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                final int col = ST_ACCENTS[idx];
                final int cardBg = ST_BGS[idx];
                final int txtCol = ST_TEXTS[idx];
                boolean sel = (curAccent & 0xFFFFFF) == (col & 0xFFFFFF);

                LinearLayout card = new LinearLayout(getContext());
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(dp(12), dp(12), dp(12), dp(12));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(cardBg);
                bg.setCornerRadius(dp(18));
                if (sel) bg.setStroke(dp(2.2f), col);
                else bg.setStroke(dp(1), (cardBg & 0xFFFFFF) > 0x777777 ? 0x26000000 : 0x22FFFFFF);
                card.setBackground(bg);
                card.setClickable(true);

                FrameLayout strip = new FrameLayout(getContext());
                GradientDrawable sbg = new GradientDrawable();
                sbg.setColor(mixHex(cardBg, col, 0.13f));
                sbg.setCornerRadius(dp(12));
                strip.setBackground(sbg);

                LinearLayout rowInner = new LinearLayout(getContext());
                rowInner.setGravity(Gravity.CENTER_VERTICAL);

                // Left mini toggle: OFF state (tinted track, accent knob at left)
                FrameLayout offPill = new FrameLayout(getContext());
                GradientDrawable opg = new GradientDrawable();
                opg.setColor(mixHex(cardBg, col, 0.32f));
                opg.setCornerRadius(dp(11));
                offPill.setBackground(opg);
                View offKnob = new View(getContext());
                GradientDrawable okg = new GradientDrawable();
                okg.setShape(GradientDrawable.OVAL);
                okg.setColor(col);
                offKnob.setBackground(okg);
                FrameLayout.LayoutParams oklp = new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.LEFT | Gravity.CENTER_VERTICAL);
                oklp.leftMargin = dp(2.5f);
                offPill.addView(offKnob, oklp);
                rowInner.addView(offPill, new LinearLayout.LayoutParams(dp(30), dp(18)));

                // Right mini toggle: ON state (accent track, bright knob at right)
                FrameLayout onPill = new FrameLayout(getContext());
                GradientDrawable npg = new GradientDrawable();
                npg.setColor(col);
                npg.setCornerRadius(dp(11));
                onPill.setBackground(npg);
                View onKnob = new View(getContext());
                GradientDrawable nkg = new GradientDrawable();
                nkg.setShape(GradientDrawable.OVAL);
                nkg.setColor(idx == 5 ? 0xFF1A1A1A : Color.WHITE);
                onKnob.setBackground(nkg);
                FrameLayout.LayoutParams nklp = new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
                nklp.rightMargin = dp(2.5f);
                onPill.addView(onKnob, nklp);
                LinearLayout.LayoutParams nplp = new LinearLayout.LayoutParams(dp(30), dp(18));
                nplp.leftMargin = dp(14);
                rowInner.addView(onPill, nplp);

                strip.addView(rowInner, new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
                LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
                card.addView(strip, stlp);

                TextView t = new TextView(getContext());
                t.setText(ST_TITLES[idx]);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextColor(txtCol);
                t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = dp(10);
                card.addView(t, tlp);

                TextView s = new TextView(getContext());
                s.setText(ST_SUBS[idx]);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                s.setTextColor(ColorUtils.setAlphaComponent(txtCol, 190));
                s.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = dp(2);
                card.addView(s, slp);

                card.setOnClickListener(v -> {
                    LiquidThemeAdapter.setAutoThemeEnabled(false);
                    LiquidGlassBridge.applyAccentColor(col);
                    rebuildContent();
                });

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(card, lp);
            }
            grid.addView(row);
        }
        box.addView(grid);
    }

    private void addWallpaperGrid(LinearLayout box) {
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(LinearLayout.VERTICAL);
        LiquidBuiltInWallpapers.Item[] items = LiquidBuiltInWallpapers.ITEMS;
        for (int r = 0; r < items.length; r += 3) {
            LinearLayout row = new LinearLayout(getContext());
            for (int c = 0; c < 3; c++) {
                final int idx = r + c;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(102), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                if (idx < items.length) {
                    FrameLayout card = wallpaperThumb(items[idx]);
                    row.addView(card, lp);
                } else {
                    View empty = new View(getContext());
                    row.addView(empty, lp);
                }
            }
            grid.addView(row);
        }
        box.addView(grid);
    }

    private FrameLayout wallpaperThumb(final LiquidBuiltInWallpapers.Item item) {
        final boolean selected = LiquidBuiltInWallpapers.isItemActive(item);
        FrameLayout card = new FrameLayout(getContext());
        card.setClickable(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
            }
        });
        card.setClipToOutline(true);

        ImageView iv = new ImageView(getContext());
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.Bitmap bmp = LiquidBuiltInWallpapers.getThumb(item);
        if (bmp != null) iv.setImageBitmap(bmp);
        else iv.setBackgroundColor(0xFF2D2540);
        card.addView(iv, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if (item.accentColor != 0) {
            View dot = new View(getContext());
            GradientDrawable dd = new GradientDrawable();
            dd.setShape(GradientDrawable.OVAL);
            dd.setColor(item.accentColor);
            dd.setStroke(dp(2), 0xFFFFFFFF);
            dot.setBackground(dd);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP | Gravity.RIGHT);
            dlp.setMargins(0, dp(6), dp(6), 0);
            card.addView(dot, dlp);
        }
        TextView label = new TextView(getContext());
        label.setText(item.accentColor != 0 ? "✦ " + item.name : item.name);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(Color.WHITE);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.BOTTOM | Gravity.START);
        label.setPadding(dp(7), dp(20), dp(5), dp(6));
        label.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xB8000000}));
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM);
        card.addView(label, llp);

        // Border drawn on top of image so selection frame is always visible
        View border = new View(getContext());
        GradientDrawable bd = new GradientDrawable();
        bd.setColor(Color.TRANSPARENT);
        bd.setCornerRadius(dp(12));
        if (selected) bd.setStroke(dp(3), LiquidGramConfig.get().getAccentColor());
        else bd.setStroke(dp(1), 0x22FFFFFF);
        border.setBackground(bd);
        card.addView(border, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        card.setOnClickListener(v -> {
            LiquidBuiltInWallpapers.applyInstant(item);
            Toast.makeText(getContext(), "Живые обои: " + item.name + (item.accentColor != 0 ? " + акцент" : ""), Toast.LENGTH_SHORT).show();
            rebuildContent();
        });
        return card;
    }

    private LinearLayout card(LinearLayout parent, boolean horizontal) {
        if ("tg_section_card".equals(parent.getTag())) {
            boolean hasContent = false;
            for (int i = 0; i < parent.getChildCount(); i++) {
                if (!"divider".equals(parent.getChildAt(i).getTag())) { hasContent = true; break; }
            }
            if (hasContent) {
                View div = new View(getContext());
                div.setTag("divider");
                div.setBackgroundColor(0x22FFFFFF);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
                dlp.leftMargin = dp(64);
                parent.addView(div, dlp);
            }
        }
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        c.setGravity(horizontal ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        c.setPadding(horizontal ? dp(14) : dp(16), horizontal ? dp(9) : dp(8), horizontal ? dp(14) : dp(16), horizontal ? dp(9) : dp(8));
        c.setMinimumHeight(dp(50));
        android.graphics.drawable.RippleDrawable ripple = new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(Theme.multAlpha(LiquidGramConfig.get().getAccentColor(), 0.16f)),
                null, new android.graphics.drawable.ColorDrawable(Color.WHITE));
        c.setBackground(ripple);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        parent.addView(c, lp);
        return c;
    }

    private void addSwitch(LinearLayout box, String title, String sub, boolean checked, boolean enabled, Runnable onToggle) {
        LinearLayout row = card(box, true);
        row.setClickable(true);
        row.setAlpha(enabled ? 1f : 0.5f);
        addRowIcon(row, title);
        LinearLayout texts = new LinearLayout(getContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = makeText(getContext(), 14.5f, Theme.key_windowBackgroundWhiteBlackText, false);
        t.setText(title);
        TextView s = makeText(getContext(), 11.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
        s.setText(sub == null ? "" : sub);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TogglePill pill = new TogglePill(getContext());
        pill.checked = checked;
        pill.enabledBg = enabled;
        pill.setAlpha(enabled ? 1f : 0.45f);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(48), dp(28));
        plp.leftMargin = dp(12);
        row.addView(pill, plp);

        row.setOnClickListener(v -> {
            if (!enabled) return;
            pill.setCheckedSmooth(!pill.checked);
            onToggle.run();
            scheduleRebuildAfterToggle();
        });
    }

    private void addAction(LinearLayout box, String title, String sub, String value, Runnable onClick) {
        LinearLayout row = card(box, true);
        row.setClickable(true);
        addRowIcon(row, title);
        LinearLayout texts = new LinearLayout(getContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = makeText(getContext(), 14.5f, Theme.key_windowBackgroundWhiteBlackText, false);
        t.setText(title);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = makeText(getContext(), 11.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
            s.setText(sub);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null) {
            TextView v = makeText(getContext(), 13f, Theme.key_windowBackgroundWhiteBlueText, false);
            v.setText(value);
            v.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.leftMargin = dp(10);
            row.addView(v, vlp);
        }
        row.setOnClickListener(v -> {
            try {
                onClick.run();
            } catch (Throwable err) {
                FileLog.e("LiquidGram: settings action failed: " + title, err);
                try { Toast.makeText(getContext(), "Не удалось открыть раздел: " + title, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
            }
        });
    }

    private void addSlider(LinearLayout box, String title, float min, float max, float current, String suffix, boolean fps, IntConsumer cb) {
        LinearLayout row = card(box, false);
        LinearLayout top = new LinearLayout(getContext());
        TextView t = makeText(getContext(), 14f, Theme.key_windowBackgroundWhiteBlackText, false);
        t.setText(title);
        TextView v = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteBlueText, false);
        v.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        v.setText(Math.round(current) + suffix);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(v);
        SeekBar sb = new SeekBar(getContext());
        sb.setMax(1000);
        int accent = LiquidGramConfig.get().getAccentColor();
        sb.setProgressTintList(ColorStateList.valueOf(accent));
        sb.setThumbTintList(ColorStateList.valueOf(accent));
        sb.setProgress(Math.max(0, Math.min(1000, Math.round((current - min) / (max - min) * 1000f))));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int prog, boolean fromUser) {
                if (!fromUser) return;
                float val = min + (max - min) * (prog / 1000f);
                if (fps) val = Math.round(val / 5f) * 5f;
                v.setText(Math.round(val) + suffix);
                cb.accept(Math.round(val));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        row.addView(top);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30));
        slp.topMargin = dp(2);
        row.addView(sb, slp);
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private TextView pillButton(String text, float sp, boolean selected) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(selected ? Color.WHITE : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        if (selected) {
            bg.setColor(LiquidGramConfig.get().getAccentColor());
            bg.setStroke(dp(1), 0x66FFFFFF);
        } else {
            bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), 0.45f));
            bg.setStroke(dp(1), 0x44FFFFFF);
        }
        tv.setBackground(bg);
        return tv;
    }

    private void openByClass(String className) {
        try {
            Class<?> cls = Class.forName(className);
            BaseFragment frag = (BaseFragment) cls.getDeclaredConstructor().newInstance();
            presentFragment(frag);
        } catch (Throwable e) {
            FileLog.e("LiquidGram: open extera screen failed " + className, e);
            try {
                Toast.makeText(getParentActivity(), "Не удалось открыть раздел extera", Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private String currentThemeMode() {
        boolean glass = LiquidGramConfig.get().isFullGlass();
        boolean dark = Theme.isCurrentThemeDark();
        if (glass) return dark ? "glass_dark" : "glass_light";
        return dark ? "dark" : "light";
    }

    private static LiquidGramConfig cfgEx() {
        return LiquidGramConfig.get();
    }

    private void showSpyLog() {
        try {
            java.util.ArrayList<String> lines = LiquidSpy.getLog();
            String[] items = lines.isEmpty()
                    ? new String[]{"Журнал пуст. Включи «Шпион: сохранять удалённые» — перехваченные сообщения остаются прямо в чате."}
                    : lines.toArray(new String[0]);
            new android.app.AlertDialog.Builder(getContext())
                    .setTitle("Шпион — сохранено за сессию: " + LiquidSpy.getSessionSaved())
                    .setItems(items, null)
                    .setPositiveButton("Очистить журнал", (d, w) -> { LiquidSpy.clearLog(); rebuildContent(); })
                    .setNegativeButton("Закрыть", null)
                    .show();
        } catch (Throwable err) {
            FileLog.e("LiquidGram: showSpyLog failed", err);
        }
    }

    private void toggleDayNightNow() {
        try {
            Theme.ThemeInfo ti = Theme.getActiveTheme();
            String key = ti != null && ti.isDark() ? "Blue" : "Dark Blue";
            Theme.ThemeInfo next = Theme.getTheme(key);
            if (next != null) {
                Theme.switchThemeWithReveal(next, false, -1, null);
                Theme.turnOffAutoNight(this);
                Theme.refreshThemeColors();
            }
        } catch (Throwable t) {
            FileLog.e("LiquidGram: toggle day/night failed", t);
        }
    }

    private void applyThemeMode(String mode) {
        try {
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            final boolean glass = mode.startsWith("glass");
            cfg.setFullGlass(glass);
            LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, glass);
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, glass);
            String themeKey;
            if ("glass_dark".equals(mode) || "dark".equals(mode)) themeKey = "Dark Blue";
            else if ("glass_light".equals(mode) || "light".equals(mode)) themeKey = "Blue";
            else themeKey = "Night";
            Theme.ThemeInfo ti = Theme.getTheme(themeKey);
            if (ti != null) {
                Context ctx = ApplicationLoader.applicationContext;
                if (ctx != null) {
                    ctx.getSharedPreferences("themeconfig", Context.MODE_PRIVATE).edit()
                            .putString(ti.isDark() ? "lastDarkTheme" : "lastDayTheme", ti.getKey()).apply();
                }
                if (ti != Theme.getActiveTheme()) Theme.switchThemeWithReveal(ti, false, -1, null);
                Theme.turnOffAutoNight(this);
            }
            Theme.refreshThemeColors();
            cfg.notifyListeners();
        } catch (Throwable e) {
            FileLog.e("LiquidGram: apply theme failed", e);
        }
        rebuildContent();
    }

    private void applyColorTheme(int index) {
        if (index < 0 || index >= COLOR_THEME_NAMES.length) return;
        LiquidGlassBridge.applyAccentColor(COLOR_THEME_ACCENTS[index]);
        LiquidGramConfig cfg = LiquidGramConfig.get();
        if (!"video".equals(cfg.getWallpaperType()) && !"gif".equals(cfg.getWallpaperType())) {
            cfg.setWallpaperPreset(COLOR_THEME_PRESETS[index]);
        }
        cfg.notifyListeners();
        rebuildContent();
    }

    private static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static TextView makeText(Context c, float sp, int colorKey, boolean bold) {
        TextView tv = new TextView(c);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(Theme.getColor(colorKey));
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return tv;
    }


    private void addRowIcon(LinearLayout row, String title) {
        String t = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        int kind = 13;
        int color = LiquidGramConfig.get().getAccentColor();
        if (t.contains("режим призрак")) { kind = 0; color = 0xFF8B5CF6; }
        else if (t.contains("прочит")) { kind = 1; color = 0xFF7C5CFC; }
        else if (t.contains("печатает")) { kind = 2; color = 0xFF5E8BFF; }
        else if (t.contains("скрывать онлайн") || t.contains("статус онлайн")) { kind = 19; color = 0xFF19B8D8; }
        else if (t.contains("истори")) { kind = 4; color = 0xFFEC4899; }
        else if (t.contains("liquidglass · тёмная") || t.contains("liquidglass · темная")) { kind = 11; color = 0xFF6366F1; }
        else if (t.contains("liquidglass · светлая")) { kind = 10; color = 0xFFF59E0B; }
        else if (t.contains("обычная тёмная") || t.contains("обычная темная")) { kind = 24; color = 0xFF64748B; }
        else if (t.contains("ночь")) { kind = 25; color = 0xFF4F46E5; }
        else if (t.contains("полный liquidglass") || t.contains("полный стекл")) { kind = 5; color = 0xFF0EA5E9; }
        else if (t.contains("прозрачность стекла")) { kind = 6; color = 0xFF14B8A6; }
        else if (t.contains("плотность карточек")) { kind = 20; color = 0xFF2DD4BF; }
        else if (t.contains("живые обои на всех")) { kind = 18; color = 0xFF3B82F6; }
        else if (t.contains("живые обои в чатах")) { kind = 21; color = 0xFF6366F1; }
        else if (t.contains("своё видео") || t.contains("свое видео")) { kind = 7; color = 0xFFA855F7; }
        else if (t.contains("gif") || t.contains("webp")) { kind = 8; color = 0xFFF59E0B; }
        else if (t.contains("автоцвет темы")) { kind = 12; color = 0xFFD946EF; }
        else if (t.contains("градиент")) { kind = 26; color = 0xFFEC4899; }
        else if (t.contains("плагин")) { kind = 14; color = 0xFF10B981; }
        else if (t.contains("все настройки extera")) { kind = 13; color = 0xFF10B981; }
        else if (t.equals("общие")) { kind = 27; color = 0xFF64748B; }
        else if (t.contains("внешний вид")) { kind = 28; color = 0xFF8B5CF6; }
        else if (t.contains("чаты extera")) { kind = 21; color = 0xFF3B82F6; }
        else if (t.contains("другие функции")) { kind = 29; color = 0xFFF97316; }
        else if (t.contains("автопроверка")) { kind = 30; color = 0xFF06B6D4; }
        else if (t.contains("проверить") || t.contains("проверка")) { kind = 16; color = 0xFF3B82F6; }
        else if (t.contains("автоскачивание")) { kind = 15; color = 0xFF22C55E; }
        else if (t.contains("github") || t.contains("репозитор")) { kind = 17; color = 0xFF7C3AED; }
        android.widget.ImageView iv = new android.widget.ImageView(getContext());
        iv.setImageDrawable(new GlyphTileDrawable(color, kind));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.rightMargin = dp(12);
        row.addView(iv, 0, lp);
    }

    private static class GlyphTileDrawable extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int bgColor;
        private final int kind;
        private android.graphics.LinearGradient lg;

        GlyphTileDrawable(int color, int kind) {
            this.bgColor = color;
            this.kind = kind;
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect bounds) {
            int r = Color.red(bgColor), g = Color.green(bgColor), b = Color.blue(bgColor);
            int top = Color.rgb(Math.min(255, r + 26), Math.min(255, g + 26), Math.min(255, b + 26));
            int bot = Color.rgb((int)(r * 0.78f), (int)(g * 0.78f), (int)(b * 0.78f));
            lg = new android.graphics.LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom, top, bot, android.graphics.Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float l = b.left, t = b.top, r = b.right, bt = b.bottom;
            float w = r - l, h = bt - t;
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setShader(lg);
            canvas.drawRoundRect(l, t, r, bt, w * 0.28f, w * 0.28f, p);
            p.setShader(null);

            float cx = l + w / 2f, cy = t + h / 2f;
            float s = w * 0.22f; // icon half-size ~ 22% of tile
            p.setColor(Color.WHITE);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, w * 0.05f));
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);

            switch (kind) {
                case 0: { // ghost
                    canvas.drawRoundRect(cx - s, cy - s, cx + s, cy + s * 0.85f, s * 0.85f, s * 0.85f, p);
                    canvas.drawLine(cx - s, cy + s * 0.3f, cx - s, cy + s * 0.9f, p);
                    canvas.drawLine(cx + s, cy + s * 0.3f, cx + s, cy + s * 0.9f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setColor(bgColor);
                    canvas.drawCircle(cx - s * 0.38f, cy - s * 0.15f, s * 0.16f, p);
                    canvas.drawCircle(cx + s * 0.38f, cy - s * 0.15f, s * 0.16f, p);
                    break;
                }
                case 1: { // shield check
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(cx, cy - s);
                    path.lineTo(cx + s * 0.85f, cy - s * 0.6f);
                    path.lineTo(cx + s * 0.75f, cy + s * 0.35f);
                    path.lineTo(cx, cy + s);
                    path.lineTo(cx - s * 0.75f, cy + s * 0.35f);
                    path.lineTo(cx - s * 0.85f, cy - s * 0.6f);
                    path.close();
                    canvas.drawPath(path, p);
                    canvas.drawLine(cx - s * 0.35f, cy, cx - s * 0.05f, cy + s * 0.3f, p);
                    canvas.drawLine(cx - s * 0.05f, cy + s * 0.3f, cx + s * 0.4f, cy - s * 0.25f, p);
                    break;
                }
                case 2: { // typing dots
                    canvas.drawRoundRect(cx - s, cy - s * 0.75f, cx + s, cy + s * 0.75f, s * 0.35f, s * 0.35f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawCircle(cx - s * 0.5f, cy, s * 0.11f, p);
                    canvas.drawCircle(cx, cy, s * 0.11f, p);
                    canvas.drawCircle(cx + s * 0.5f, cy, s * 0.11f, p);
                    break;
                }
                case 3: { // globe
                    canvas.drawCircle(cx, cy, s, p);
                    canvas.drawOval(cx - s * 0.45f, cy - s, cx + s * 0.45f, cy + s, p);
                    canvas.drawLine(cx - s * 0.92f, cy, cx + s * 0.92f, cy, p);
                    break;
                }
                case 4: { // book / story
                    canvas.drawRoundRect(cx - s * 0.85f, cy - s * 0.9f, cx + s * 0.85f, cy + s * 0.9f, s * 0.2f, s * 0.2f, p);
                    canvas.drawLine(cx, cy - s * 0.9f, cx, cy + s * 0.9f, p);
                    break;
                }
                case 5: { // lens / magnifier
                    canvas.drawCircle(cx - s * 0.2f, cy - s * 0.2f, s * 0.68f, p);
                    canvas.drawLine(cx + s * 0.32f, cy + s * 0.32f, cx + s * 0.92f, cy + s * 0.92f, p);
                    break;
                }
                case 6: { // droplet
                    android.graphics.Path d = new android.graphics.Path();
                    d.moveTo(cx, cy - s);
                    d.cubicTo(cx + s, cy, cx + s, cy + s * 0.85f, cx, cy + s * 0.85f);
                    d.cubicTo(cx - s, cy + s * 0.85f, cx - s, cy, cx, cy - s);
                    canvas.drawPath(d, p);
                    break;
                }
                case 7: { // film / video
                    canvas.drawRoundRect(cx - s, cy - s * 0.78f, cx + s, cy + s * 0.78f, s * 0.22f, s * 0.22f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    android.graphics.Path tr = new android.graphics.Path();
                    tr.moveTo(cx - s * 0.25f, cy - s * 0.35f);
                    tr.lineTo(cx + s * 0.42f, cy);
                    tr.lineTo(cx - s * 0.25f, cy + s * 0.35f);
                    tr.close();
                    canvas.drawPath(tr, p);
                    break;
                }
                case 8: { // image
                    canvas.drawRoundRect(cx - s, cy - s * 0.8f, cx + s, cy + s * 0.8f, s * 0.2f, s * 0.2f, p);
                    canvas.drawLine(cx - s * 0.8f, cy + s * 0.45f, cx - s * 0.25f, cy - s * 0.15f, p);
                    canvas.drawLine(cx - s * 0.25f, cy - s * 0.15f, cx + s * 0.3f, cy + s * 0.45f, p);
                    break;
                }
                case 10: { // sun
                    canvas.drawCircle(cx, cy, s * 0.5f, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        canvas.drawLine(cx + (float)(Math.cos(a) * s * 0.72f), cy + (float)(Math.sin(a) * s * 0.72f),
                                cx + (float)(Math.cos(a) * s), cy + (float)(Math.sin(a) * s), p);
                    }
                    break;
                }
                case 11: { // moon crescent
                    android.graphics.Path mp = new android.graphics.Path();
                    mp.arcTo(cx - s * 0.85f, cy - s * 0.9f, cx + s * 0.85f, cy + s * 0.9f, 55, 255, false);
                    mp.arcTo(cx - s * 0.2f, cy - s * 0.7f, cx + s * 1.1f, cy + s * 0.7f, 235, -215, false);
                    mp.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawPath(mp, p);
                    break;
                }
                case 12: { // sparkle
                    android.graphics.Path st = new android.graphics.Path();
                    st.moveTo(cx, cy - s);
                    st.lineTo(cx + s * 0.26f, cy - s * 0.26f);
                    st.lineTo(cx + s, cy);
                    st.lineTo(cx + s * 0.26f, cy + s * 0.26f);
                    st.lineTo(cx, cy + s);
                    st.lineTo(cx - s * 0.26f, cy + s * 0.26f);
                    st.lineTo(cx - s, cy);
                    st.lineTo(cx - s * 0.26f, cy - s * 0.26f);
                    st.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawPath(st, p);
                    break;
                }
                case 14: { // terminal plugin
                    canvas.drawRoundRect(cx - s, cy - s * 0.8f, cx + s, cy + s * 0.8f, s * 0.2f, s * 0.2f, p);
                    canvas.drawLine(cx - s * 0.5f, cy - s * 0.2f, cx - s * 0.15f, cy + s * 0.05f, p);
                    canvas.drawLine(cx - s * 0.15f, cy + s * 0.05f, cx - s * 0.5f, cy + s * 0.3f, p);
                    canvas.drawLine(cx + s * 0.05f, cy + s * 0.3f, cx + s * 0.5f, cy + s * 0.3f, p);
                    break;
                }
                case 15: { // download
                    canvas.drawLine(cx, cy - s * 0.9f, cx, cy + s * 0.35f, p);
                    canvas.drawLine(cx - s * 0.45f, cy - s * 0.05f, cx, cy + s * 0.4f, p);
                    canvas.drawLine(cx + s * 0.45f, cy - s * 0.05f, cx, cy + s * 0.4f, p);
                    canvas.drawLine(cx - s * 0.85f, cy + s * 0.8f, cx + s * 0.85f, cy + s * 0.8f, p);
                    break;
                }
                case 16: { // refresh arc
                    canvas.drawArc(cx - s * 0.85f, cy - s * 0.85f, cx + s * 0.85f, cy + s * 0.85f, -40, 275, false, p);
                    break;
                }
                case 17: { // link
                    canvas.drawCircle(cx - s * 0.35f, cy, s * 0.45f, p);
                    canvas.drawCircle(cx + s * 0.35f, cy, s * 0.45f, p);
                    break;
                }
                case 18: { // live wallpaper landscape + sun
                    canvas.drawRoundRect(cx - s, cy - s * 0.85f, cx + s, cy + s * 0.85f, s * 0.22f, s * 0.22f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawCircle(cx + s * 0.38f, cy - s * 0.32f, s * 0.2f, p);
                    canvas.drawLine(cx - s * 0.85f, cy + s * 0.5f, cx - s * 0.2f, cy - s * 0.2f, p);
                    canvas.drawLine(cx - s * 0.2f, cy - s * 0.2f, cx + s * 0.85f, cy + s * 0.55f, p);
                    break;
                }
                case 19: { // eye off
                    canvas.drawArc(cx - s, cy - s * 0.65f, cx + s, cy + s * 0.65f, 15, 150, false, p);
                    canvas.drawArc(cx - s, cy - s * 0.65f, cx + s, cy + s * 0.65f, 195, 150, false, p);
                    canvas.drawLine(cx - s * 0.95f, cy - s * 0.95f, cx + s * 0.95f, cy + s * 0.95f, p);
                    break;
                }
                case 20: { // stacked cards layers
                    android.graphics.Path l1 = new android.graphics.Path();
                    l1.moveTo(cx, cy - s); l1.lineTo(cx + s, cy - s * 0.4f); l1.lineTo(cx, cy + s * 0.2f); l1.lineTo(cx - s, cy - s * 0.4f); l1.close();
                    canvas.drawPath(l1, p);
                    canvas.drawLine(cx - s, cy + s * 0.1f, cx, cy + s * 0.7f, p);
                    canvas.drawLine(cx, cy + s * 0.7f, cx + s, cy + s * 0.1f, p);
                    break;
                }
                case 21: { // chat bubble
                    canvas.drawRoundRect(cx - s, cy - s * 0.85f, cx + s, cy + s * 0.6f, s * 0.4f, s * 0.4f, p);
                    canvas.drawLine(cx - s * 0.4f, cy + s * 0.6f, cx - s * 0.5f, cy + s * 0.95f, p);
                    canvas.drawLine(cx - s * 0.5f, cy + s * 0.95f, cx + s * 0.15f, cy + s * 0.6f, p);
                    break;
                }
                case 24: { // half dark circle
                    canvas.drawCircle(cx, cy, s * 0.88f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawArc(cx - s * 0.6f, cy - s * 0.6f, cx + s * 0.6f, cy + s * 0.6f, 90, 180, true, p);
                    break;
                }
                case 25: { // star night
                    android.graphics.Path st = new android.graphics.Path();
                    for (int i = 0; i < 10; i++) {
                        double a = -Math.PI / 2 + i * Math.PI / 5;
                        float rr = (i % 2 == 0) ? s : s * 0.45f;
                        float px = cx + (float) Math.cos(a) * rr, py = cy + (float) Math.sin(a) * rr;
                        if (i == 0) st.moveTo(px, py); else st.lineTo(px, py);
                    }
                    st.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawPath(st, p);
                    break;
                }
                case 26: { // gradient card swatch
                    canvas.drawRoundRect(cx - s * 0.9f, cy - s * 0.85f, cx + s * 0.9f, cy + s * 0.85f, s * 0.3f, s * 0.3f, p);
                    canvas.drawLine(cx - s * 0.5f, cy - s * 0.4f, cx + s * 0.5f, cy + s * 0.4f, p);
                    canvas.drawLine(cx - s * 0.2f, cy - s * 0.5f, cx + s * 0.5f, cy + s * 0.1f, p);
                    break;
                }
                case 27: { // sliders horizontal
                    canvas.drawLine(cx - s, cy - s * 0.45f, cx + s, cy - s * 0.45f, p);
                    canvas.drawLine(cx - s, cy + s * 0.45f, cx + s, cy + s * 0.45f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawCircle(cx - s * 0.3f, cy - s * 0.45f, s * 0.22f, p);
                    canvas.drawCircle(cx + s * 0.35f, cy + s * 0.45f, s * 0.22f, p);
                    break;
                }
                case 28: { // palette
                    canvas.drawCircle(cx, cy, s * 0.92f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawCircle(cx - s * 0.3f, cy - s * 0.3f, s * 0.14f, p);
                    canvas.drawCircle(cx + s * 0.3f, cy - s * 0.3f, s * 0.14f, p);
                    canvas.drawCircle(cx - s * 0.35f, cy + s * 0.28f, s * 0.14f, p);
                    break;
                }
                case 29: { // lightning bolt
                    android.graphics.Path bolt = new android.graphics.Path();
                    bolt.moveTo(cx + s * 0.2f, cy - s); bolt.lineTo(cx - s * 0.6f, cy + s * 0.15f); bolt.lineTo(cx, cy + s * 0.15f);
                    bolt.lineTo(cx - s * 0.2f, cy + s); bolt.lineTo(cx + s * 0.6f, cy - s * 0.15f); bolt.lineTo(cx, cy - s * 0.15f); bolt.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawPath(bolt, p);
                    break;
                }
                case 30: { // bell
                    canvas.drawArc(cx - s * 0.75f, cy - s * 0.85f, cx + s * 0.75f, cy + s * 0.65f, 180, 180, false, p);
                    canvas.drawLine(cx - s * 0.75f, cy, cx - s * 0.95f, cy + s * 0.5f, p);
                    canvas.drawLine(cx + s * 0.75f, cy, cx + s * 0.95f, cy + s * 0.5f, p);
                    canvas.drawLine(cx - s * 0.95f, cy + s * 0.5f, cx + s * 0.95f, cy + s * 0.5f, p);
                    canvas.drawLine(cx - s * 0.2f, cy + s * 0.8f, cx + s * 0.2f, cy + s * 0.8f, p);
                    break;
                }
                case 13: // extera grid
                default: {
                    canvas.drawRoundRect(cx - s, cy - s, cx + s, cy + s, s * 0.25f, s * 0.25f, p);
                    canvas.drawLine(cx, cy - s, cx, cy + s, p);
                    canvas.drawLine(cx - s, cy, cx + s, cy, p);
                    break;
                }
            }
        }

        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private static class TogglePill extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean checked;
        boolean enabledBg;

        TogglePill(Context c) {
            super(c);
            setClickable(false);
        }

        private float progress = -1f;
        private android.animation.ValueAnimator anim;

        void setCheckedSmooth(boolean target) {
            if (anim != null) anim.cancel();
            checked = target;
            float start = progress < 0f ? (target ? 0f : 1f) : progress;
            float end = target ? 1f : 0f;
            anim = android.animation.ValueAnimator.ofFloat(start, end);
            anim.setDuration(230L);
            anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
            anim.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (progress < 0f) progress = checked ? 1f : 0f;
            int accent = LiquidGramConfig.get().getAccentColor();
            // Smooth color blend grey -> accent by progress
            int tr = Math.round(Color.red(0xFF747B88) + (Color.red(accent) - Color.red(0xFF747B88)) * progress);
            int tg = Math.round(Color.green(0xFF747B88) + (Color.green(accent) - Color.green(0xFF747B88)) * progress);
            int tb = Math.round(Color.blue(0xFF747B88) + (Color.blue(accent) - Color.blue(0xFF747B88)) * progress);
            paint.setColor(Color.rgb(tr, tg, tb));
            canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            paint.setColor(0x44FFFFFF);
            canvas.drawRoundRect(paint.getStrokeWidth() * 0.5f, paint.getStrokeWidth() * 0.5f, w - paint.getStrokeWidth() * 0.5f, h - paint.getStrokeWidth() * 0.5f, h / 2f, h / 2f, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            float r = h / 2f - dp(2.5f);
            float cx = h / 2f + progress * (w - h);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, h / 2f, r, paint);
        }
    }
}
