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
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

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
    private ScrollView scrollView;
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
    private static final int[] FPS_VALUES = {15, 24, 30, 45, 60};

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("LiquidGram");
        simpleActionBar.setBackgroundColor(Color.TRANSPARENT);
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        rootView = new FrameLayout(context);
        rootView.setBackgroundColor(Color.TRANSPARENT);
        fragmentView = rootView;

        scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(Color.TRANSPARENT);
        scrollView.setClipToPadding(false);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(10), dp(4), dp(10), dp(24));
        scrollView.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int headerH = statusBarHeight(context) + dp(56);
        rootView.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT, 0, headerH, 0, 0));
        rootView.addView(simpleActionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        buildContent();
        return rootView;
    }

    private static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(24);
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
            rebuildContent();
        }
    }

    private void buildContent() {
        content.removeAllViews();
        headerKeys.clear();

        // Quick section navigation (2 x 3 grid of native buttons)
        LinearLayout navCard = card(content, false);
        for (int r = 0; r < 2; r++) {
            LinearLayout line = new LinearLayout(getContext());
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                TextView chip = pillButton(sectionNames[idx], 12f, false);
                chip.setOnClickListener(v -> jumpToSection(idx));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                line.addView(chip, lp);
            }
            navCard.addView(line);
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
        }

        // 3. Live wallpapers — PC-style grid + random / classic / fps
        LinearLayout wall = section("wall", "СТАНДАРТНЫЕ ЖИВЫЕ ОБОИ LIQUIDGRAM");
        if (wall != null) {
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            TextView hint = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
            hint.setText("Нажми на превью — живые обои включатся сразу. Видео кэшируется и работает офлайн.");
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
            fpsLabel.setText("Частота кадров: " + cfg.getWallpaperFps() + " FPS");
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

        // 4. Theme & accent
        LinearLayout theme = section("theme", "ТЕМА ОФОРМЛЕНИЯ И АКЦЕНТ");
        if (theme != null) {
            String cur = currentThemeMode();
            addAction(theme, "LiquidGlass · тёмная", "Тёмная основа + стекло и обои", "glass_dark".equals(cur) ? "✓" : null, () -> applyThemeMode("glass_dark"));
            addAction(theme, "LiquidGlass · светлая", "Светлая основа + стекло и обои", "glass_light".equals(cur) ? "✓" : null, () -> applyThemeMode("glass_light"));
            addAction(theme, "Обычная тёмная тема", "Без стекла", "dark".equals(cur) ? "✓" : null, () -> applyThemeMode("dark"));
            addAction(theme, "Ночь AMOLED", "Чёрная тема без стекла", null, () -> applyThemeMode("night"));
            final LiquidGramConfig cfg = LiquidGramConfig.get();
            addSwitch(theme, "Градиентные фоны профилей", "Цветные шапки профилей", cfg.isProfileGradients(), true, () -> cfg.setProfileGradients(!cfg.isProfileGradients()));

            LinearLayout ctGrid = new LinearLayout(getContext());
            ctGrid.setOrientation(LinearLayout.VERTICAL);
            ctGrid.setPadding(dp(4), dp(4), dp(4), dp(2));
            int curAccent = cfg.getAccentColor();
            for (int r = 0; r < 2; r++) {
                LinearLayout line = new LinearLayout(getContext());
                for (int c = 0; c < 3; c++) {
                    final int idx = r * 3 + c;
                    int col = COLOR_THEME_ACCENTS[idx];
                    TextView chip = new TextView(getContext());
                    chip.setText(COLOR_THEME_NAMES[idx]);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    chip.setTextColor(Color.WHITE);
                    chip.setGravity(Gravity.CENTER);
                    GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{col, Color.rgb(col >> 16 & 255, col >> 8 & 255, col & 255)});
                    bg.setCornerRadius(dp(12));
                    if ((col & 0xFFFFFF) == (curAccent & 0xFFFFFF)) bg.setStroke(dp(2), Color.WHITE);
                    chip.setBackground(bg);
                    chip.setOnClickListener(v -> applyColorTheme(idx));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                    lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                    line.addView(chip, lp);
                }
                ctGrid.addView(line);
            }
            theme.addView(ctGrid);

            LinearLayout dots = new LinearLayout(getContext());
            dots.setGravity(Gravity.CENTER_VERTICAL);
            dots.setPadding(dp(6), dp(8), dp(6), dp(8));
            for (int color : ACCENT_PRESETS) {
                final int col = color;
                View dot = new View(getContext());
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(color);
                if ((color & 0xFFFFFF) == (curAccent & 0xFFFFFF)) bg.setStroke(dp(3), Color.WHITE);
                dot.setBackground(bg);
                dot.setOnClickListener(v -> {
                    LiquidGlassBridge.applyAccentColor(col);
                    rebuildContent();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
                lp.setMargins(dp(6), dp(2), dp(6), dp(2));
                dots.addView(dot, lp);
            }
            theme.addView(dots);
        }

        // 5. ExteraGram settings — fully moved inside LiquidGram settings
        LinearLayout extera = section("extera", "НАСТРОЙКИ EXTERAGRAM");
        if (extera != null) {
            addAction(extera, "Все настройки exteraGram", "Полное меню настроек exteraGram со всеми разделами", "Открыть ›", () -> openByClass("com.exteragram.messenger.preferences.MainPreferencesActivity"));
            addAction(extera, "Общие", "Язык, поведение интерфейса, дополнения", null, () -> openByClass("com.exteragram.messenger.preferences.GeneralPreferencesActivity"));
            addAction(extera, "Внешний вид exteraGram", "Нижняя панель, навигация, табы, значки", null, () -> openByClass("com.exteragram.messenger.preferences.appearance.AppearancePreferencesActivity"));
            addAction(extera, "Чаты exteraGram", "Оформление чатов, свайпы, пузыри", null, () -> openByClass("com.exteragram.messenger.preferences.chats.ChatsPreferencesActivity"));
            addAction(extera, "Другие функции exteraGram", "Прочие возможности и модификации", null, () -> openByClass("com.exteragram.messenger.preferences.OtherPreferencesActivity"));
            addAction(extera, "Плагины exteraGram", "Python-плагины .plugin и их настройки", null, () -> openByClass("com.exteragram.messenger.plugins.ui.PluginsActivity"));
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

        TextView done = makeText(getContext(), 16f, Theme.key_windowBackgroundWhiteBlueText, true);
        done.setText("Готово");
        done.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        done.setPadding(dp(16), dp(14), dp(16), dp(10));
        done.setOnClickListener(v -> finishFragment());
        content.addView(done);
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

    private LinearLayout section(String key, String title) {
        boolean open = !collapsed.contains(key);
        TextView header = makeText(getContext(), 12.5f, Theme.key_windowBackgroundWhiteBlueText, true);
        header.setText((open ? "▾  " : "▸  ") + title);
        header.setTextColor(LiquidGramConfig.get().getAccentColor());
        header.setPadding(dp(10), dp(12), dp(10), dp(5));
        header.setClickable(true);
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout holder = new LinearLayout(getContext());
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setTag(key);
        holder.addView(header);
        holder.addView(box);
        box.setVisibility(open ? View.VISIBLE : View.GONE);
        header.setOnClickListener(v -> {
            if (collapsed.contains(key)) collapsed.remove(key);
            else collapsed.add(key);
            rebuildContent();
        });
        content.addView(holder);
        return box;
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

        TextView label = new TextView(getContext());
        label.setText(item.name);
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
            Toast.makeText(getContext(), "Живые обои: " + item.name, Toast.LENGTH_SHORT).show();
            rebuildContent();
        });
        return card;
    }

    private LinearLayout card(LinearLayout parent, boolean horizontal) {
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        c.setGravity(horizontal ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        float a = Math.max(0.35f, LiquidGramConfig.get().getRowAlphaIdle());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), a));
        bg.setCornerRadius(dp(15));
        bg.setStroke(dp(0.8f), 0x26FFFFFF);
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(2.5f), 0, dp(2.5f));
        parent.addView(c, lp);
        return c;
    }

    private void addSwitch(LinearLayout box, String title, String sub, boolean checked, boolean enabled, Runnable onToggle) {
        LinearLayout row = card(box, true);
        row.setClickable(true);
        row.setAlpha(enabled ? 1f : 0.5f);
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
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(40), dp(24));
        plp.leftMargin = dp(12);
        row.addView(pill, plp);

        row.setOnClickListener(v -> {
            if (!enabled) return;
            onToggle.run();
            rebuildContent();
        });
    }

    private void addAction(LinearLayout box, String title, String sub, String value, Runnable onClick) {
        LinearLayout row = card(box, true);
        row.setClickable(true);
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
        row.setOnClickListener(v -> onClick.run());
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

    private static class TogglePill extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean checked;
        boolean enabledBg;

        TogglePill(Context c) {
            super(c);
            setClickable(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            paint.setColor(enabledBg ? LiquidGramConfig.get().getAccentColor() : 0x55666666);
            canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
            float r = h / 2f - dp(3);
            float cx = checked ? w - h / 2f : h / 2f;
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, h / 2f, r, paint);
        }
    }
}
