package org.telegram.messenger.liquidgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
import java.util.List;

/** Clean LiquidGram settings screen with real rounded glass cards and reliable touch handling. */
public class LiquidGramSettingsActivity extends BaseFragment {

    private static final int REQ_VIDEO = 7421;
    private static final int REQ_GIF = 7422;

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_SWITCH = 1;
    private static final int TYPE_SLIDER = 2;
    private static final int TYPE_ACTION = 3;
    private static final int TYPE_PRESETS = 4;
    private static final int TYPE_ACCENTS = 5;
    private static final int TYPE_INFO = 6;
    private static final int TYPE_COLOR_THEMES = 7;

    private FrameLayout rootView;
    private RecyclerListView listView;
    private Adapter adapter;
    private final List<Row> rows = new ArrayList<>();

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
                if (id == -1) {
                    finishFragment();
                }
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
        rootView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        rootView.addView(simpleActionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        buildRows();
        adapter.notifyDataSetChanged();
        return rootView;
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
        buildRows();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if ((requestCode == REQ_VIDEO || requestCode == REQ_GIF) && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) {
                return;
            }
            try {
                ApplicationLoader.applicationContext.getContentResolver()
                        .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            if (requestCode == REQ_VIDEO) {
                LiquidGramConfig.get().setWallpaperVideo(uri.toString());
            } else {
                LiquidGramConfig.get().setWallpaperGif(uri.toString());
            }
            LiquidGramConfig.get().setLiveWallpaperEverywhere(true);
            LiquidWallpaperEngine.get().refreshAllWallpaperViews();
            rebuild();
        }
    }

    private void addHeader(String title) {
        Row r = new Row();
        r.type = TYPE_HEADER;
        r.title = title;
        rows.add(r);
    }

    private void addSwitch(String title, String subtitle, boolean checked, boolean enabled, Runnable onToggle) {
        Row r = new Row();
        r.type = TYPE_SWITCH;
        r.title = title;
        r.subtitle = subtitle;
        r.checked = checked;
        r.enabled = enabled;
        r.onToggle = onToggle;
        rows.add(r);
    }

    private void addSlider(String title, float min, float max, float current, String suffix, boolean fps, IntConsumer cb) {
        Row r = new Row();
        r.type = TYPE_SLIDER;
        r.title = title;
        r.min = min;
        r.max = max;
        r.current = current;
        r.valueText = Math.round(current) + suffix;
        r.fpsSlider = fps;
        r.onSlider = cb;
        rows.add(r);
    }

    private void addAction(String title, String subtitle, String value, Runnable onClick) {
        Row r = new Row();
        r.type = TYPE_ACTION;
        r.title = title;
        r.subtitle = subtitle;
        r.valueText = value;
        r.onClick = onClick;
        rows.add(r);
    }

    private void buildRows() {
        rows.clear();
        final LiquidGramConfig cfg = LiquidGramConfig.get();

        // 1. Ghost Mode at the top
        addHeader("РЕЖИМ ПРИЗРАКА");
        addSwitch("Режим призрака",
                "Собеседники не увидят прочтение, печать и ваш онлайн" + (LiquidGhostMode.isEnabled() ? " · заблокировано за сессию: " + LiquidGhostMode.getSessionBlockedCount() : ""),
                LiquidGhostMode.isEnabled(), true, () -> LiquidGhostMode.setEnabled(!LiquidGhostMode.isEnabled()));
        boolean gm = LiquidGhostMode.isEnabled();
        addSwitch("Не отмечать сообщения прочитанными", "Галочки «прочитано» у собеседника не появятся", LiquidGhostMode.isBlockRead(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_read", !LiquidGhostMode.isBlockRead()));
        addSwitch("Не показывать «печатает…»", "Статус набора текста не отправляется (загрузка файлов работает)", LiquidGhostMode.isBlockTyping(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_typing", !LiquidGhostMode.isBlockTyping()));
        addSwitch("Скрывать онлайн-статус", "При входе не передавать онлайн; при выходе из режима вернётся сразу", LiquidGhostMode.isBlockOnline(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_online", !LiquidGhostMode.isBlockOnline()));
        addSwitch("Не отмечать истории просмотренными", "Истории можно смотреть анонимно", LiquidGhostMode.isBlockStories(), gm,
                () -> LiquidGhostMode.setOption("ghost_block_stories", !LiquidGhostMode.isBlockStories()));

        // 2. Theme
        addHeader("ТЕМА ОФОРМЛЕНИЯ");
        String currentMode = currentThemeMode();
        addThemeRow("LiquidGlass · тёмная", "Стекло, преломление и живые обои · тёмная основа", "glass_dark", currentMode);
        addThemeRow("LiquidGlass · светлая", "Стекло, преломление и живые обои · светлая основа", "glass_light", currentMode);
        addThemeRow("Тёмная", "Обычная тёмная тема без стекла", "dark", currentMode);
        addThemeRow("Светлая", "Обычная светлая тема без стекла", "light", currentMode);
        addThemeRow("Ночь", "Чёрная AMOLED-тема", "night", currentMode);

        Row themesLabel = new Row();
        themesLabel.type = TYPE_INFO;
        themesLabel.title = "Цветовые темы";
        themesLabel.valueText = "акцент + живой пресет";
        rows.add(themesLabel);

        Row ct = new Row();
        ct.type = TYPE_COLOR_THEMES;
        rows.add(ct);

        // 3. Full LiquidGlass
        addHeader("ПОЛНЫЙ LIQUIDGLASS");
        addSwitch("Полный LiquidGlass", "Стекло с линзой и преломлением на панелях, меню и кнопках", cfg.isFullGlass(), true, () -> {
            cfg.setFullGlass(!cfg.isFullGlass());
            LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, cfg.isFullGlass());
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, cfg.isFullGlass());
            Theme.refreshThemeColors();
        });
        addSlider("Прозрачность стекла", 10f, 80f, cfg.getGlassTintAlpha() * 100f, "%", false, v -> cfg.setGlassTintAlpha(v / 100f));
        addSlider("Прозрачность карточек и строк", 5f, 70f, cfg.getRowAlphaIdle() * 100f, "%", false, v -> cfg.setRowAlphaIdle(v / 100f));

        // 4. Live wallpapers + built-in PC videos
        addHeader("ЖИВЫЕ ВИДЕО-ОБОИ И ОБОИ ВЕЗДЕ");
        addAction("Встроенные живые видео-обои",
                "21 видео с ПК LiquidGram: Неон, Космос, Дождь, Океан…",
                LiquidBuiltInWallpapers.itemByVideoUrl(cfg.getWallpaperUri()) != null ? "активны" : "21 шт.",
                () -> presentFragment(new LiquidVideoWallpapersActivity()));

        addSwitch("Живые обои на всех экранах", "Видны между строками и преломляются стеклом интерфейса", cfg.isLiveWallpaperEverywhere(), true, () -> {
            cfg.setLiveWallpaperEverywhere(!cfg.isLiveWallpaperEverywhere());
            Theme.refreshThemeColors();
        });
        addSwitch("Живые обои в чатах", "И под стеклянной панелью ввода сообщений", cfg.isLiveWallpaperInChats(), true, () -> {
            cfg.setLiveWallpaperInChats(!cfg.isLiveWallpaperInChats());
            Theme.refreshThemeColors();
        });

        Row presetsLabel = new Row();
        presetsLabel.type = TYPE_INFO;
        presetsLabel.title = "Живой пресет (движущийся градиент)";
        presetsLabel.valueText = LiquidWallpaperEngine.PRESET_NAMES[cfg.getWallpaperPreset()];
        rows.add(presetsLabel);

        Row presets = new Row();
        presets.type = TYPE_PRESETS;
        rows.add(presets);

        addAction("Выбрать своё видео", "MP4 / WebM, повторяется без звука", "video".equals(cfg.getWallpaperType()) && cfg.getWallpaperUri().startsWith("content:") ? "своё" : null, () -> {
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("video/*");
                startActivityForResult(Intent.createChooser(intent, "Видео для живых обоев"), REQ_VIDEO);
            } catch (Throwable ignored) {
            }
        });
        addAction("Выбрать GIF / WebP", "Анимированные изображения на весь экран", "gif".equals(cfg.getWallpaperType()) ? "активно" : null, () -> {
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                startActivityForResult(Intent.createChooser(intent, "GIF для живых обоев"), REQ_GIF);
            } catch (Throwable ignored) {
            }
        });
        addSlider("Контрастная вуаль поверх обоев", 0f, 75f, cfg.getWallpaperDim() * 100f, "%", false, v -> cfg.setWallpaperDim(v / 100f));
        addSlider("Обновление стекла под обоями", 10f, 60f, cfg.getWallpaperFps(), " FPS", true, v -> cfg.setWallpaperFps(v));

        // 5. Brand defaults from desktop
        addHeader("ФИРМЕННЫЕ НАСТРОЙКИ LIQUIDGRAM");
        addSwitch("Фоны профилей", "Градиенты и цветные фоны профилей (по умолчанию выключены)", cfg.isProfileGradients(), true, () -> cfg.setProfileGradients(!cfg.isProfileGradients()));

        Row accentInfo = new Row();
        accentInfo.type = TYPE_INFO;
        accentInfo.title = "Акцентный цвет интерфейса";
        accentInfo.valueText = "#" + String.format("%06X", cfg.getAccentColor() & 0xFFFFFF);
        rows.add(accentInfo);

        Row accents = new Row();
        accents.type = TYPE_ACCENTS;
        rows.add(accents);

        // 6. Ecosystem & updater
        addHeader("EXTERAGRAM ПЛАГИНЫ И ОБНОВЛЕНИЯ");
        addAction("Плагины exteraGram", "Python-плагины .plugin совместимы с движком exteraGram", null, () -> {
            try {
                Class<?> cls = Class.forName("com.exteragram.messenger.plugins.ui.PluginsActivity");
                presentFragment((BaseFragment) cls.getDeclaredConstructor().newInstance());
            } catch (Throwable e) {
                FileLog.e("LiquidGram: open plugins failed", e);
            }
        });
        addSwitch("Автопроверка обновлений", "Проверяет GitHub LiquidGram-Android автоматически", LiquidGramUpdater.isAutoCheckEnabled(), true, () -> LiquidGramUpdater.setAutoCheckEnabled(!LiquidGramUpdater.isAutoCheckEnabled()));
        addSwitch("Автоскачивание обновлений", "Сама качает APK в фоне и предлагает одну кнопку «Установить»", LiquidGramUpdater.isAutoDownloadEnabled(), true, () -> LiquidGramUpdater.setAutoDownloadEnabled(!LiquidGramUpdater.isAutoDownloadEnabled()));
        addAction("Проверить обновления", "Релизы GitHub: icyzeNGH/LiquidGram", BuildConfig.VERSION_NAME,
                () -> LiquidGramUpdater.checkForUpdate(getParentActivity(), true));
        addAction("О проекте LiquidGram", "LiquidGram " + BuildConfig.VERSION_NAME + " Android · исходники на GitHub", null, () -> {
            try {
                getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/icyzeNGH/LiquidGram-Android")));
            } catch (Throwable ignored) {
            }
        });
    }

    private void addThemeRow(String title, String subtitle, String mode, String currentMode) {
        addAction(title, subtitle, mode.equals(currentMode) ? "✓ выбрано" : null, () -> applyThemeMode(mode));
    }

    private String currentThemeMode() {
        boolean glass = LiquidGramConfig.get().isFullGlass();
        boolean dark = Theme.isCurrentThemeDark();
        if (glass) {
            return dark ? "glass_dark" : "glass_light";
        }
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
            if ("glass_dark".equals(mode) || "dark".equals(mode)) {
                themeKey = "Dark Blue";
            } else if ("glass_light".equals(mode) || "light".equals(mode)) {
                themeKey = "Blue";
            } else {
                themeKey = "Night";
            }
            Theme.ThemeInfo ti = Theme.getTheme(themeKey);
            if (ti != null) {
                Context ctx = ApplicationLoader.applicationContext;
                if (ctx != null) {
                    ctx.getSharedPreferences("themeconfig", Context.MODE_PRIVATE).edit()
                            .putString(ti.isDark() ? "lastDarkTheme" : "lastDayTheme", ti.getKey()).apply();
                }
                if (ti != Theme.getActiveTheme()) {
                    Theme.switchThemeWithReveal(ti, false, -1, null);
                }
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
        if (index < 0 || index >= COLOR_THEME_NAMES.length) {
            return;
        }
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
        if (bold) {
            tv.setTypeface(Typeface.DEFAULT_BOLD);
        }
        tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return tv;
    }

    private static GradientDrawable roundedBg(int color, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    /** Clean compact toggle pill (no Material Switch tint quirks). */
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
            int accent = LiquidGramConfig.get().getAccentColor();
            paint.setColor(onTint ? accent : 0x55666666);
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
                TextView tv = makeText(c, 13, Theme.key_windowBackgroundWhiteBlueText, true);
                FrameLayout outer = outer(c, false);
                tv.setPadding(dp(10), dp(12), dp(10), dp(4));
                outer.addView(tv, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = tv;
                root = outer;
            } else if (viewType == TYPE_SWITCH || viewType == TYPE_INFO || viewType == TYPE_ACTION) {
                LinearLayout l = new LinearLayout(c);
                l.setOrientation(LinearLayout.HORIZONTAL);
                l.setGravity(Gravity.CENTER_VERTICAL);
                l.setPadding(dp(16), dp(12), dp(16), dp(12));
                LinearLayout texts = new LinearLayout(c);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView title = makeText(c, 15.5f, Theme.key_windowBackgroundWhiteBlackText, false);
                TextView sub = makeText(c, 12.5f, Theme.key_windowBackgroundWhiteGrayText2, false);
                texts.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                texts.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                l.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                FrameLayout outer = outer(c, true);
                outer.addView(l, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = title;
                h.subtitle = sub;
                root = outer;

                if (viewType == TYPE_SWITCH) {
                    TogglePill pill = new TogglePill(c);
                    h.pill = pill;
                    l.addView(pill, new LinearLayout.LayoutParams(dp(40), dp(24)));
                    l.setPadding(dp(16), dp(10), dp(16), dp(10));
                } else {
                    TextView value = makeText(c, 13.5f, Theme.key_windowBackgroundWhiteBlueText, false);
                    value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                    value.setMaxWidth(dp(110));
                    value.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    vlp.leftMargin = dp(12);
                    l.addView(value, vlp);
                    h.value = value;
                }
            } else if (viewType == TYPE_SLIDER) {
                LinearLayout l = new LinearLayout(c);
                l.setOrientation(LinearLayout.VERTICAL);
                LinearLayout top = new LinearLayout(c);
                TextView title = makeText(c, 15f, Theme.key_windowBackgroundWhiteBlackText, false);
                TextView value = makeText(c, 13.5f, Theme.key_windowBackgroundWhiteBlueText, false);
                value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vlp.leftMargin = dp(12);
                top.addView(value, vlp);
                SeekBar sb = new SeekBar(c);
                sb.setMax(1000);
                l.addView(top);
                LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, dp(32));
                sblp.topMargin = dp(2);
                l.addView(sb, sblp);
                l.setPadding(dp(16), dp(12), dp(16), dp(8));

                FrameLayout outer = outer(c, true);
                outer.addView(l, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                h = new Holder(outer);
                h.title = title;
                h.value = value;
                h.seekBar = sb;
                root = outer;
            } else {
                FrameLayout outer = outer(c, viewType != TYPE_INFO);
                h = new Holder(outer);
                root = outer;
                if (viewType == TYPE_PRESETS) {
                    LinearLayout l = new LinearLayout(c);
                    l.setPadding(dp(6), dp(8), dp(6), dp(8));
                    outer.addView(l);
                    h.container = l;
                } else if (viewType == TYPE_ACCENTS) {
                    LinearLayout l = new LinearLayout(c);
                    l.setGravity(Gravity.CENTER_VERTICAL);
                    l.setPadding(dp(10), dp(8), dp(10), dp(8));
                    outer.addView(l);
                    h.container = l;
                } else if (viewType == TYPE_COLOR_THEMES) {
                    HorizontalScrollView scroll = new HorizontalScrollView(c);
                    scroll.setHorizontalScrollBarEnabled(false);
                    scroll.setClipToPadding(false);
                    LinearLayout l = new LinearLayout(c);
                    l.setPadding(dp(8), dp(4), dp(8), dp(8));
                    scroll.addView(l, new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                    outer.addView(scroll);
                    h.container = l;
                }
            }

            // Critical: set MATCH_PARENT LayoutParams BEFORE first measure, not in onBind!
            root.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            h.itemView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return h;
        }

        private FrameLayout outer(Context c, boolean cardBg) {
            FrameLayout outer = new FrameLayout(c);
            outer.setPadding(dp(10), dp(4), dp(10), dp(4));
            return outer;
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder vh, int position) {
            Holder h = (Holder) vh;
            Row row = rows.get(position);
            FrameLayout outer = (FrameLayout) vh.itemView;

            if (row.type == TYPE_HEADER) {
                h.title.setText(row.title);
                return;
            }

            boolean hasCard = row.type != TYPE_PRESETS && row.type != TYPE_ACCENTS && row.type != TYPE_COLOR_THEMES;
            if (hasCard && outer.getChildCount() > 0) {
                View child = outer.getChildAt(0);
                int bgColor = Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), row.enabled ? LiquidGramConfig.get().getRowAlphaIdle() : LiquidGramConfig.get().getRowAlphaIdle() * 0.5f);
                GradientDrawable bg = roundedBg(bgColor, dp(14));
                child.setBackground(bg);
            }
            vh.itemView.setAlpha(row.enabled ? 1f : 0.5f);
            vh.itemView.setOnClickListener(null);

            switch (row.type) {
                case TYPE_SWITCH: {
                    h.title.setText(row.title);
                    h.subtitle.setText(row.subtitle == null ? "" : row.subtitle);
                    h.subtitle.setVisibility(row.subtitle == null ? View.GONE : View.VISIBLE);
                    h.pill.onTint = row.enabled;
                    h.pill.checked = row.checked;
                    h.pill.invalidate();
                    vh.itemView.setOnClickListener(v -> {
                        if (!row.enabled || row.onToggle == null) {
                            return;
                        }
                        row.onToggle.run();
                        // If toggle did not notify config, refresh explicitly.
                        v.postDelayed(() -> rebuild(), 60);
                    });
                    break;
                }
                case TYPE_INFO:
                case TYPE_ACTION: {
                    h.title.setText(row.title);
                    if (row.type == TYPE_INFO) {
                        h.subtitle.setVisibility(View.GONE);
                    } else {
                        h.subtitle.setText(row.subtitle == null ? "" : row.subtitle);
                        h.subtitle.setVisibility(row.subtitle == null ? View.GONE : View.VISIBLE);
                    }
                    h.value.setText(row.valueText == null ? "" : row.valueText);
                    h.value.setVisibility(row.valueText == null ? View.GONE : View.VISIBLE);
                    if (row.type == TYPE_ACTION && row.onClick != null) {
                        TypedValue out = new TypedValue();
                        outer.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true);
                        outer.getChildAt(0).setForeground(vh.itemView.getContext().getResources().getDrawable(out.resourceId, null));
                        vh.itemView.setOnClickListener(v -> row.onClick.run());
                    }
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
                            if (!fromUser) {
                                return;
                            }
                            float val = row.min + (row.max - row.min) * (prog / 1000f);
                            if (row.fpsSlider) {
                                val = Math.round(val / 5f) * 5f;
                            }
                            h.value.setText(Math.round(val) + suffix);
                            if (row.onSlider != null) {
                                row.onSlider.accept(Math.round(val));
                            }
                        }

                        @Override
                        public void onStartTrackingTouch(SeekBar seekBar) {
                        }

                        @Override
                        public void onStopTrackingTouch(SeekBar seekBar) {
                        }
                    });
                    break;
                }
                case TYPE_PRESETS: {
                    LinearLayout c = h.container;
                    c.removeAllViews();
                    LiquidGramConfig cfg = LiquidGramConfig.get();
                    for (int i = 0; i < LiquidWallpaperEngine.PRESET_NAMES.length; i++) {
                        final int index = i;
                        TextView chip = new TextView(c.getContext());
                        chip.setText(PRESET_NAMES_SHORT[i]);
                        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                        chip.setGravity(Gravity.CENTER);
                        chip.setTextColor(Color.WHITE);
                        boolean selected = "preset".equals(cfg.getWallpaperType()) && cfg.getWallpaperPreset() == i;
                        GradientDrawable bg = roundedBg(selected ? cfg.getAccentColor() : 0x665A3DB0, dp(16));
                        if (selected) {
                            bg.setStroke(dp(1.5f), Color.WHITE);
                        }
                        chip.setBackground(bg);
                        chip.setOnClickListener(v -> {
                            cfg.setWallpaperPreset(index);
                            rebuild();
                        });
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
                        lp.leftMargin = dp(3);
                        lp.rightMargin = dp(3);
                        c.addView(chip, lp);
                    }
                    break;
                }
                case TYPE_COLOR_THEMES: {
                    LinearLayout c = h.container;
                    c.removeAllViews();
                    int currentAccent = LiquidGramConfig.get().getAccentColor();
                    for (int i = 0; i < COLOR_THEME_NAMES.length; i++) {
                        final int index = i;
                        final int col = COLOR_THEME_ACCENTS[i];
                        TextView card = new TextView(c.getContext());
                        card.setText(COLOR_THEME_NAMES[i]);
                        card.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        card.setGravity(Gravity.CENTER);
                        card.setTextColor(Color.WHITE);
                        boolean selected = (col & 0x00FFFFFF) == (currentAccent & 0x00FFFFFF);
                        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                                new int[]{col, ColorUtilsBlend(col, 0xFF140C28, 0.55f)});
                        bg.setCornerRadius(dp(16));
                        if (selected) {
                            bg.setStroke(dp(2), Color.WHITE);
                        }
                        card.setBackground(bg);
                        card.setOnClickListener(v -> applyColorTheme(index));
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(104), dp(52));
                        lp.leftMargin = dp(5);
                        lp.rightMargin = dp(5);
                        c.addView(card, lp);
                    }
                    break;
                }
                case TYPE_ACCENTS: {
                    LinearLayout c = h.container;
                    c.removeAllViews();
                    int currentAccent = LiquidGramConfig.get().getAccentColor();
                    for (int color : ACCENT_PRESETS) {
                        final int col = color;
                        View dot = new View(c.getContext());
                        GradientDrawable bg = new GradientDrawable();
                        bg.setShape(GradientDrawable.OVAL);
                        bg.setColor(color);
                        if ((color & 0x00FFFFFF) == (currentAccent & 0x00FFFFFF)) {
                            bg.setStroke(dp(3), Color.WHITE);
                        }
                        dot.setBackground(bg);
                        dot.setOnClickListener(v -> {
                            LiquidGlassBridge.applyAccentColor(col);
                            rebuild();
                        });
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
                        lp.leftMargin = dp(5);
                        lp.rightMargin = dp(5);
                        c.addView(dot, lp);
                    }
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
