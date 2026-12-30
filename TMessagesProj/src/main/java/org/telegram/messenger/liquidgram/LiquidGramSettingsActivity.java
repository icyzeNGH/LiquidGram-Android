package org.telegram.messenger.liquidgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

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
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compact LiquidGram settings with sections, collapsible groups, section quick-jump chips,
 * exteraGram settings built inside, and clicks routed through RecyclerListView.OnItemClickListener.
 */
public class LiquidGramSettingsActivity extends BaseFragment {

    private static final int REQ_VIDEO = 7421;
    private static final int REQ_GIF = 7422;

    private static final int TYPE_TABS = 0;
    private static final int TYPE_HEADER = 1;
    private static final int TYPE_SWITCH = 2;
    private static final int TYPE_SLIDER = 3;
    private static final int TYPE_ACTION = 4;
    private static final int TYPE_PRESETS = 5;
    private static final int TYPE_ACCENTS = 6;
    private static final int TYPE_INFO = 7;
    private static final int TYPE_COLOR_THEMES = 8;

    private FrameLayout rootView;
    private RecyclerListView listView;
    private Adapter adapter;
    private final List<Row> rows = new ArrayList<>();
    private final Set<String> collapsed = new HashSet<>();
    private final List<Integer> headerPositions = new ArrayList<>();
    private final String[] sectionKeys = {"ghost", "glass", "wall", "theme", "extera", "update"};
    private final String[] sectionLabels = {"Призрак", "Стекло", "Обои", "Тема", "Extera", "Обновл."};

    private static final int[] ACCENT_PRESETS = {
            0xFF9B72F2, 0xFF6C63FF, 0xFF3D8BEB, 0xFF2BB5A0,
            0xFF55CA47, 0xFFF5A623, 0xFFEF5350, 0xFFE040FB
    };
    private static final String[] COLOR_THEME_NAMES = {
            "Фиолет Liquid", "Океан", "Изумруд", "Закат", "Роза", "Неон"
    };
    private static final int[] COLOR_THEME_ACCENTS = {
            0xFF9B72F2, 0xFF3D8BEB, 0xFF2BB5A0, 0xFFF5A623, 0xFFE040FB, 0xFFEF5350
    };
    private static final int[] COLOR_THEME_PRESETS = {0, 4, 1, 3, 5, 2};
    private static final String[] PRESET_NAMES_SHORT = {
            "Фиолет", "Аврора", "Неон", "Закат", "Океан", "Кварц"
    };

    private static class Row {
        int type;
        String sectionKey;
        String title;
        String subtitle;
        String valueText;
        boolean checked;
        boolean enabled = true;
        Float min, max, current;
        boolean fpsSlider;
        Runnable onClick;
        Runnable onToggle;
        IntConsumer onSlider;
    }

    private interface IntConsumer {
        void accept(int value);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("LiquidGram");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        rootView = new FrameLayout(context);
        rootView.setBackgroundColor(Color.TRANSPARENT);
        fragmentView = rootView;
        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setSectionsDrawBackground(false);
        listView.setClipToPadding(false);
        listView.setAdapter(adapter = new Adapter());
        listView.setOnItemClickListener((view, position) -> handleRowClick(position));
        rootView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        rootView.addView(simpleActionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        buildRows();
        adapter.notifyDataSetChanged();
        return rootView;
    }

    private void handleRowClick(int position) {
        if (position < 0 || position >= rows.size()) return;
        Row row = rows.get(position);
        if (row.type == TYPE_HEADER) {
            if (collapsed.contains(row.sectionKey)) collapsed.remove(row.sectionKey);
            else collapsed.add(row.sectionKey);
            rebuild();
        } else if (row.type == TYPE_SWITCH && row.enabled && row.onToggle != null) {
            row.onToggle.run();
            rebuild();
        } else if (row.type == TYPE_ACTION && row.onClick != null) {
            row.onClick.run();
        }
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onResume() {
        super.onResume();
        LiquidGramConfig.get().addListener(configChangedListener);
        rebuild();
    }

    @Override
    public void onPause() {
        super.onPause();
        LiquidGramConfig.get().removeListener(configChangedListener);
    }

    private final Runnable configChangedListener = () -> AndroidUtilities.runOnUIThread(this::rebuild);

    private void rebuild() {
        int scrollY = listView != null ? listView.computeVerticalScrollOffset() : 0;
        buildRows();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void jumpToSection(int idx) {
        if (idx < 0 || idx >= sectionKeys.length || listView == null) return;
        String key = sectionKeys[idx];
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type == TYPE_HEADER && key.equals(rows.get(i).sectionKey)) {
                ((LinearLayoutManager) listView.getLayoutManager()).scrollToPositionWithOffset(i, dp(54));
                return;
            }
        }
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
            rebuild();
        }
    }

    private void addHeader(String key, String title) {
        if (collapsed.contains(key)) {
            // still add header (marked collapsed), skip body via helper
        }
        Row r = new Row();
        r.type = TYPE_HEADER;
        r.sectionKey = key;
        r.title = (collapsed.contains(key) ? "▸  " : "▾  ") + title;
        rows.add(r);
        headerPositions.add(rows.size() - 1);
    }

    private boolean open(String key) {
        return !collapsed.contains(key);
    }

    private void addSwitch(String section, String title, String subtitle, boolean checked, boolean enabled, Runnable onToggle) {
        if (!open(section)) return;
        Row r = new Row();
        r.type = TYPE_SWITCH;
        r.sectionKey = section;
        r.title = title;
        r.subtitle = subtitle;
        r.checked = checked;
        r.enabled = enabled;
        r.onToggle = onToggle;
        rows.add(r);
    }

    private void addSlider(String section, String title, float min, float max, float current, String suffix, boolean fps, IntConsumer cb) {
        if (!open(section)) return;
        Row r = new Row();
        r.type = TYPE_SLIDER;
        r.sectionKey = section;
        r.title = title;
        r.min = min;
        r.max = max;
        r.current = current;
        r.valueText = Math.round(current) + suffix;
        r.fpsSlider = fps;
        r.onSlider = cb;
        rows.add(r);
    }

    private void addAction(String section, String title, String subtitle, String value, Runnable onClick) {
        if (!open(section)) return;
        Row r = new Row();
        r.type = TYPE_ACTION;
        r.sectionKey = section;
        r.title = title;
        r.subtitle = subtitle;
        r.valueText = value;
        r.onClick = onClick;
        rows.add(r);
    }

    private void addCustom(Row r, String section) {
        if (!open(section)) return;
        r.sectionKey = section;
        rows.add(r);
    }

    private void buildRows() {
        rows.clear();
        headerPositions.clear();
        final LiquidGramConfig cfg = LiquidGramConfig.get();

        Row tabs = new Row();
        tabs.type = TYPE_TABS;
        rows.add(tabs);

        // 1. Ghost Mode
        addHeader("ghost", "РЕЖИМ ПРИЗРАКА");
        addSwitch("ghost", "Режим призрака",
                "Не отправлять прочтение, печать и онлайн" + (LiquidGhostMode.isEnabled() ? " · скрыто: " + LiquidGhostMode.getSessionBlockedCount() : ""),
                LiquidGhostMode.isEnabled(), true, () -> LiquidGhostMode.setEnabled(!LiquidGhostMode.isEnabled()));
        boolean gm = LiquidGhostMode.isEnabled();
        addSwitch("ghost", "Скрывать прочтение", "Не отмечать сообщения прочитанными", LiquidGhostMode.isBlockRead(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_read", !LiquidGhostMode.isBlockRead()));
        addSwitch("ghost", "Скрывать «печатает…»", "Статус набора текста не уходит", LiquidGhostMode.isBlockTyping(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_typing", !LiquidGhostMode.isBlockTyping()));
        addSwitch("ghost", "Скрывать онлайн", "Не передавать статус онлайна", LiquidGhostMode.isBlockOnline(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_online", !LiquidGhostMode.isBlockOnline()));
        addSwitch("ghost", "Тайные истории", "Не отмечать истории просмотренными", LiquidGhostMode.isBlockStories(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_stories", !LiquidGhostMode.isBlockStories()));

        // 2. LiquidGlass
        addHeader("glass", "ПОЛНЫЙ LIQUIDGLASS");
        addSwitch("glass", "Полный LiquidGlass", "Линза, преломление и блюр поверх живых обоев", cfg.isFullGlass(), true, () -> {
            cfg.setFullGlass(!cfg.isFullGlass());
            LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, cfg.isFullGlass());
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, cfg.isFullGlass());
            Theme.refreshThemeColors();
        });
        addSlider("glass", "Прозрачность стекла", 10f, 80f, cfg.getGlassTintAlpha() * 100f, "%", false, v -> cfg.setGlassTintAlpha(v / 100f));
        addSlider("glass", "Плотность карточек и строк", 20f, 85f, cfg.getRowAlphaIdle() * 100f, "%", false, v -> cfg.setRowAlphaIdle(v / 100f));

        // 3. Wallpapers
        addHeader("wall", "ЖИВЫЕ ВИДЕО-ОБОИ И ОБОИ ВЕЗДЕ");
        addAction("wall", "Встроенные живые видео-обои", "Короткие MP4: Неон, Дождь, Космос, Вода",
                LiquidBuiltInWallpapers.itemByVideoUrl(cfg.getWallpaperUri()) != null ? "активны" : cfg.getWallpaperType().equals("video") ? "MP4" : "14 шт.",
                () -> presentFragment(new LiquidVideoWallpapersActivity()));
        addSwitch("wall", "Живые обои на всех экранах", "Сквозь LiquidGlass и между карточками", cfg.isLiveWallpaperEverywhere(), true, () -> {
            cfg.setLiveWallpaperEverywhere(!cfg.isLiveWallpaperEverywhere());
            Theme.refreshThemeColors();
        });
        addSwitch("wall", "Живые обои в чатах", "В переписке и под стеклом ввода", cfg.isLiveWallpaperInChats(), true, () -> {
            cfg.setLiveWallpaperInChats(!cfg.isLiveWallpaperInChats());
            Theme.refreshThemeColors();
        });

        Row presets = new Row();
        presets.type = TYPE_PRESETS;
        addCustom(presets, "wall");

        addAction("wall", "Своё видео с телефона", "MP4 / WebM, без звука и по кругу", "video".equals(cfg.getWallpaperType()) && cfg.getWallpaperUri().startsWith("content:") ? "своё" : null, () -> {
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("video/*");
                startActivityForResult(Intent.createChooser(intent, "Видео для живых обоев"), REQ_VIDEO);
            } catch (Throwable ignored) {
            }
        });
        addAction("wall", "Своя GIF / WebP", "Анимированная картинка на весь экран", "gif".equals(cfg.getWallpaperType()) ? "активно" : null, () -> {
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                startActivityForResult(Intent.createChooser(intent, "GIF для живых обоев"), REQ_GIF);
            } catch (Throwable ignored) {
            }
        });
        addSlider("wall", "Вуаль поверх обоев", 0f, 75f, cfg.getWallpaperDim() * 100f, "%", false, v -> cfg.setWallpaperDim(v / 100f));
        addSlider("wall", "Частота обновления стекла", 10f, 60f, cfg.getWallpaperFps(), " FPS", true, v -> cfg.setWallpaperFps(v));

        // 4. Theme
        addHeader("theme", "ТЕМА И АКЦЕНТ");
        String currentMode = currentThemeMode();
        addThemeRow("LiquidGlass · тёмная", "Тёмная основа + стекло", "glass_dark", currentMode);
        addThemeRow("LiquidGlass · светлая", "Светлая основа + стекло", "glass_light", currentMode);
        addThemeRow("Тёмная / Светлая классика", "Переключить без стекла", "dark", currentMode);
        addSwitch("theme", "Фоны профилей", "Градиентные шапки профилей", cfg.isProfileGradients(), true, () -> cfg.setProfileGradients(!cfg.isProfileGradients()));

        Row ct = new Row();
        ct.type = TYPE_COLOR_THEMES;
        addCustom(ct, "theme");

        Row accentInfo = new Row();
        accentInfo.type = TYPE_INFO;
        accentInfo.title = "Акцентный цвет";
        accentInfo.valueText = "#" + String.format("%06X", cfg.getAccentColor() & 0xFFFFFF);
        addCustom(accentInfo, "theme");

        Row accents = new Row();
        accents.type = TYPE_ACCENTS;
        addCustom(accents, "theme");

        // 5. ExteraGram settings moved inside LiquidGram
        addHeader("extera", "НАСТРОЙКИ EXTERAGRAM");
        addAction("extera", "Все настройки exteraGram", "Полное фирменное меню exteraGram", "открыть", () -> openByClass("com.exteragram.messenger.preferences.MainPreferencesActivity"));
        addAction("extera", "Общие", "Язык, интерфейс, поведение клиента", null, () -> openByClass("com.exteragram.messenger.preferences.GeneralPreferencesActivity"));
        addAction("extera", "Внешний вид extera", "Панели, навигация, табы, иконки", null, () -> openByClass("com.exteragram.messenger.preferences.appearance.AppearancePreferencesActivity"));
        addAction("extera", "Чаты extera", "Пузыри, свайпы, быстрые действия", null, () -> openByClass("com.exteragram.messenger.preferences.chats.ChatsPreferencesActivity"));
        addAction("extera", "Другие функции", "Дополнительные возможности форка", null, () -> openByClass("com.exteragram.messenger.preferences.OtherPreferencesActivity"));
        addAction("extera", "Плагины exteraGram", "Python-плагины .plugin", null, () -> openByClass("com.exteragram.messenger.plugins.ui.PluginsActivity"));

        // 6. Updates
        addHeader("update", "АВТООБНОВЛЕНИЕ И О ПРОЕКТЕ");
        addAction("update", "Проверить обновления", "Релизы github.com/icyzeNGH/LiquidGram-Android", BuildConfig.VERSION_NAME,
                () -> LiquidGramUpdater.checkForUpdate(getParentActivity(), true));
        addSwitch("update", "Автопроверка обновлений", "Автоматически проверяет новые релизы на GitHub", LiquidGramUpdater.isAutoCheckEnabled(), true, () -> LiquidGramUpdater.setAutoCheckEnabled(!LiquidGramUpdater.isAutoCheckEnabled()));
        addSwitch("update", "Автоскачивание", "Качает APK в фоне и предлагает установку", LiquidGramUpdater.isAutoDownloadEnabled(), true, () -> LiquidGramUpdater.setAutoDownloadEnabled(!LiquidGramUpdater.isAutoDownloadEnabled()));
        addAction("update", "Репозиторий LiquidGram-Android", "Исходники, релизы и новые версии", null, () -> {
            try {
                getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/icyzeNGH/LiquidGram-Android")));
            } catch (Throwable ignored) {
            }
        });
    }

    private void openByClass(String className) {
        try {
            Class<?> cls = Class.forName(className);
            BaseFragment frag = (BaseFragment) cls.getDeclaredConstructor().newInstance();
            presentFragment(frag);
        } catch (Throwable e) {
            FileLog.e("LiquidGram: cannot open " + className, e);
            try {
                Toast.makeText(getParentActivity(), "Экран недоступен: " + e.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private void addThemeRow(String title, String subtitle, String mode, String currentMode) {
        addAction("theme", title, subtitle, mode.equals(currentMode) ? "✓ выбрано" : null, () -> applyThemeMode(mode));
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
        rebuild();
    }

    private void applyColorTheme(int index) {
        if (index < 0 || index >= COLOR_THEME_NAMES.length) return;
        LiquidGlassBridge.applyAccentColor(COLOR_THEME_ACCENTS[index]);
        LiquidGramConfig cfg = LiquidGramConfig.get();
        if (!"video".equals(cfg.getWallpaperType()) && !"gif".equals(cfg.getWallpaperType())) {
            cfg.setWallpaperPreset(COLOR_THEME_PRESETS[index]);
        }
        cfg.notifyListeners();
        rebuild();
    }

    private static int ColorUtilsBlend(int base, int mix, float amount) {
        int r = Math.round((Color.red(base) * (1f - amount)) + (Color.red(mix) * amount));
        int g = Math.round((Color.green(base) * (1f - amount)) + (Color.green(mix) * amount));
        int b = Math.round((Color.blue(base) * (1f - amount)) + (Color.blue(mix) * amount));
        return Color.rgb(r, g, b);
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

    private static GradientDrawable roundedBg(int color, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    /** Touch handler that prevents RecyclerListView from swallowing chip taps. */
    private static void bindChipTap(View v, Runnable action) {
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    view.setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    view.setPressed(false);
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                    float x = ev.getX(), y = ev.getY();
                    if (x >= -dp(8) && y >= -dp(8) && x <= view.getWidth() + dp(8) && y <= view.getHeight() + dp(8)) {
                        action.run();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false);
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
            }
            return false;
        });
    }

    private static class TogglePill extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean checked;
        boolean onTint;

        TogglePill(Context c) {
            super(c);
            setClickable(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            paint.setColor(onTint ? LiquidGramConfig.get().getAccentColor() : 0x55666666);
            canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
            float r = h / 2f - dp(3);
            float cx = checked ? w - h / 2f : h / 2f;
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, h / 2f, r, paint);
        }
    }

    private class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            Context c = parent.getContext();
            View root;
            Holder h;

            if (viewType == TYPE_HEADER) {
                TextView tv = makeText(c, 12f, Theme.key_windowBackgroundWhiteBlueText, true);
                FrameLayout outer = outer(c);
                tv.setPadding(dp(12), dp(10), dp(10), dp(4));
                outer.addView(tv, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = tv;
                root = outer;
            } else if (viewType == TYPE_SWITCH || viewType == TYPE_INFO || viewType == TYPE_ACTION) {
                LinearLayout l = new LinearLayout(c);
                l.setOrientation(LinearLayout.HORIZONTAL);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(14), dp(8), dp(14), dp(8));
                LinearLayout texts = new LinearLayout(c);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView title = makeText(c, 14.5f, Theme.key_windowBackgroundWhiteBlackText, false);
                TextView sub = makeText(c, 11.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
                texts.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                texts.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                l.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                FrameLayout outer = outer(c);
                outer.addView(l, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = title;
                h.subtitle = sub;
                root = outer;

                if (viewType == TYPE_SWITCH) {
                    TogglePill pill = new TogglePill(c);
                    h.pill = pill;
                    LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(38), dp(22));
                    plp.leftMargin = dp(10);
                    l.addView(pill, plp);
                    l.setPadding(dp(14), dp(8), dp(14), dp(8));
                } else {
                    TextView value = makeText(c, 12.5f, Theme.key_windowBackgroundWhiteBlueText, false);
                    value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                    value.setMaxWidth(dp(110));
                    value.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    vlp.leftMargin = dp(10);
                    l.addView(value, vlp);
                    h.value = value;
                }
            } else if (viewType == TYPE_SLIDER) {
                LinearLayout l = new LinearLayout(c);
                l.setOrientation(LinearLayout.VERTICAL);
                LinearLayout top = new LinearLayout(c);
                TextView title = makeText(c, 14f, Theme.key_windowBackgroundWhiteBlackText, false);
                TextView value = makeText(c, 12.5f, Theme.key_windowBackgroundWhiteBlueText, false);
                value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vlp.leftMargin = dp(12);
                top.addView(value, vlp);
                SeekBar sb = new SeekBar(c);
                sb.setMax(1000);
                sb.setPadding(0, 0, 0, 0);
                sb.setOnTouchListener((v, ev) -> {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return false;
                });
                l.addView(top);
                LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, dp(28));
                sblp.topMargin = dp(2);
                l.addView(sb, sblp);
                l.setPadding(dp(14), dp(8), dp(14), dp(6));

                FrameLayout outer = outer(c);
                outer.addView(l, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = title;
                h.value = value;
                h.seekBar = sb;
                root = outer;
            } else {
                FrameLayout outer = outer(c);
                h = new Holder(outer);
                root = outer;
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(8), dp(4), dp(8), dp(4));
                outer.addView(col, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h.container = col;
            }

            root.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return h;
        }

        private FrameLayout outer(Context c) {
            FrameLayout outer = new FrameLayout(c);
            outer.setPadding(dp(10), dp(2.5f), dp(10), dp(2.5f));
            return outer;
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder vh, int position) {
            Holder h = (Holder) vh;
            Row row = rows.get(position);
            FrameLayout outer = (FrameLayout) vh.itemView;
            outer.setForeground(null);
            vh.itemView.setOnClickListener(null);

            if (row.type == TYPE_HEADER) {
                h.title.setText(row.title);
                h.title.setTextColor(LiquidGramConfig.get().getAccentColor());
                outer.getChildAt(0).setBackground(null);
                return;
            }

            boolean hasCard = row.type != TYPE_PRESETS && row.type != TYPE_ACCENTS && row.type != TYPE_COLOR_THEMES && row.type != TYPE_TABS;
            if (hasCard && outer.getChildCount() > 0) {
                View child = outer.getChildAt(0);
                int bgColor = Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), row.enabled ? Math.max(0.52f, LiquidGramConfig.get().getRowAlphaIdle()) : 0.25f);
                GradientDrawable bg = roundedBg(bgColor, dp(14));
                bg.setStroke(dp(0.7f), 0x24FFFFFF);
                child.setBackground(bg);
            } else if (outer.getChildCount() > 0) {
                outer.getChildAt(0).setBackground(null);
            }
            vh.itemView.setAlpha(row.enabled ? 1f : 0.5f);

            switch (row.type) {
                case TYPE_TABS: {
                    LinearLayout col = h.container;
                    col.removeAllViews();
                    for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
                        LinearLayout line = new LinearLayout(col.getContext());
                        for (int c = 0; c < 3; c++) {
                            final int idx = rowIdx * 3 + c;
                            TextView chip = new TextView(col.getContext());
                            chip.setText(sectionLabels[idx]);
                            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                            chip.setGravity(Gravity.CENTER);
                            chip.setTextColor(Color.WHITE);
                            chip.setTypeface(Typeface.DEFAULT_BOLD);
                            chip.setBackground(roundedBg(Theme.multAlpha(LiquidGramConfig.get().getAccentColor(), 0.78f), dp(12)));
                            bindChipTap(chip, () -> jumpToSection(idx));
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
                            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                            line.addView(chip, lp);
                        }
                        col.addView(line);
                    }
                    break;
                }
                case TYPE_SWITCH: {
                    h.title.setText(row.title);
                    h.subtitle.setText(row.subtitle == null ? "" : row.subtitle);
                    h.subtitle.setVisibility(row.subtitle == null || row.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
                    h.pill.onTint = row.enabled;
                    h.pill.checked = row.checked;
                    h.pill.invalidate();
                    break;
                }
                case TYPE_INFO:
                case TYPE_ACTION: {
                    h.title.setText(row.title);
                    h.subtitle.setText(row.subtitle == null ? "" : row.subtitle);
                    h.subtitle.setVisibility(row.type == TYPE_INFO || row.subtitle == null || row.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
                    h.value.setText(row.valueText == null ? "" : row.valueText);
                    h.value.setVisibility(row.valueText == null ? View.GONE : View.VISIBLE);
                    break;
                }
                case TYPE_SLIDER: {
                    h.title.setText(row.title);
                    final String suffix = row.fpsSlider ? " FPS" : "%";
                    h.value.setText(Math.round(row.current) + suffix);
                    h.seekBar.setOnSeekBarChangeListener(null);
                    int progress = Math.round((row.current - row.min) / (row.max - row.min) * 1000f);
                    h.seekBar.setProgress(Math.max(0, Math.min(1000, progress)));
                    int accent = LiquidGramConfig.get().getAccentColor();
                    h.seekBar.setProgressTintList(ColorStateList.valueOf(accent));
                    h.seekBar.setThumbTintList(ColorStateList.valueOf(accent));
                    h.seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                        @Override
                        public void onProgressChanged(SeekBar seekBar, int prog, boolean fromUser) {
                            if (!fromUser) return;
                            float val = row.min + (row.max - row.min) * (prog / 1000f);
                            if (row.fpsSlider) val = Math.round(val / 5f) * 5f;
                            h.value.setText(Math.round(val) + suffix);
                            if (row.onSlider != null) row.onSlider.accept(Math.round(val));
                        }
                        @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                        @Override public void onStopTrackingTouch(SeekBar seekBar) { }
                    });
                    break;
                }
                case TYPE_PRESETS: {
                    LinearLayout col = h.container;
                    col.removeAllViews();
                    LiquidGramConfig cfg = LiquidGramConfig.get();
                    for (int rIdx = 0; rIdx < 2; rIdx++) {
                        LinearLayout line = new LinearLayout(col.getContext());
                        for (int cIdx = 0; cIdx < 3; cIdx++) {
                            final int index = rIdx * 3 + cIdx;
                            TextView chip = new TextView(col.getContext());
                            chip.setText(PRESET_NAMES_SHORT[index]);
                            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                            chip.setGravity(Gravity.CENTER);
                            chip.setTextColor(Color.WHITE);
                            boolean selected = "preset".equals(cfg.getWallpaperType()) && cfg.getWallpaperPreset() == index;
                            GradientDrawable bg = roundedBg(selected ? cfg.getAccentColor() : 0x884A3B82, dp(12));
                            if (selected) bg.setStroke(dp(1.5f), Color.WHITE);
                            chip.setBackground(bg);
                            bindChipTap(chip, () -> {
                                cfg.setWallpaperPreset(index);
                                rebuild();
                            });
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
                            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                            line.addView(chip, lp);
                        }
                        col.addView(line);
                    }
                    break;
                }
                case TYPE_COLOR_THEMES: {
                    LinearLayout col = h.container;
                    col.removeAllViews();
                    int currentAccent = LiquidGramConfig.get().getAccentColor();
                    for (int rIdx = 0; rIdx < 2; rIdx++) {
                        LinearLayout line = new LinearLayout(col.getContext());
                        for (int cIdx = 0; cIdx < 3; cIdx++) {
                            final int index = rIdx * 3 + cIdx;
                            final int colAccent = COLOR_THEME_ACCENTS[index];
                            TextView card = new TextView(col.getContext());
                            card.setText(COLOR_THEME_NAMES[index]);
                            card.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                            card.setGravity(Gravity.CENTER);
                            card.setTextColor(Color.WHITE);
                            boolean selected = (colAccent & 0x00FFFFFF) == (currentAccent & 0x00FFFFFF);
                            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                                    new int[]{colAccent, ColorUtilsBlend(colAccent, 0xFF140C28, 0.55f)});
                            bg.setCornerRadius(dp(12));
                            if (selected) bg.setStroke(dp(2), Color.WHITE);
                            card.setBackground(bg);
                            bindChipTap(card, () -> applyColorTheme(index));
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                            line.addView(card, lp);
                        }
                        col.addView(line);
                    }
                    break;
                }
                case TYPE_ACCENTS: {
                    LinearLayout col = h.container;
                    col.removeAllViews();
                    LinearLayout line = new LinearLayout(col.getContext());
                    line.setGravity(Gravity.CENTER);
                    int currentAccent = LiquidGramConfig.get().getAccentColor();
                    for (int color : ACCENT_PRESETS) {
                        final int cCol = color;
                        View dot = new View(col.getContext());
                        GradientDrawable bg = new GradientDrawable();
                        bg.setShape(GradientDrawable.OVAL);
                        bg.setColor(color);
                        if ((color & 0x00FFFFFF) == (currentAccent & 0x00FFFFFF)) bg.setStroke(dp(3), Color.WHITE);
                        dot.setBackground(bg);
                        bindChipTap(dot, () -> {
                            LiquidGlassBridge.applyAccentColor(cCol);
                            rebuild();
                        });
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
                        lp.leftMargin = dp(6);
                        lp.rightMargin = dp(6);
                        line.addView(dot, lp);
                    }
                    col.addView(line);
                    break;
                }
            }
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {
        TextView title, subtitle, value;
        TogglePill pill;
        SeekBar seekBar;
        LinearLayout container;

        Holder(View itemView) {
            super(itemView);
        }
    }
}
