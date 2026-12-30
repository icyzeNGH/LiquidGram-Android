package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

/** Catalog of the 21 built-in PC LiquidGram live video wallpapers (Mixkit 720p). */
public class LiquidVideoWallpapersActivity extends BaseFragment {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_VIDEO = 1;
    private static final int TYPE_ACTION = 2;

    private FrameLayout rootView;
    private RecyclerListView listView;
    private Adapter adapter;
    private final List<Object> items = new ArrayList<>();
    private final List<String> types = new ArrayList<>();

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("Живые видео-обои");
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

        buildItems();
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
        LiquidGramConfig.get().addListener(configChanged);
        rebuild();
    }

    @Override
    public void onPause() {
        super.onPause();
        LiquidGramConfig.get().removeListener(configChanged);
    }

    private final Runnable configChanged = () -> AndroidUtilities.runOnUIThread(this::rebuild);

    private void rebuild() {
        buildItems();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void buildItems() {
        items.clear();
        types.clear();
        String lastTag = null;
        for (LiquidBuiltInWallpapers.Item item : LiquidBuiltInWallpapers.ITEMS) {
            if (!item.tag.equals(lastTag)) {
                items.add(item.tag);
                types.add("header");
                lastTag = item.tag;
            }
            items.add(item);
            types.add("video");
        }
        items.add("clear");
        types.add("action");
    }

    private static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override
        public int getItemViewType(int position) {
            String t = types.get(position);
            if ("header".equals(t)) return TYPE_HEADER;
            if ("action".equals(t)) return TYPE_ACTION;
            return TYPE_VIDEO;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            Context c = parent.getContext();
            if (viewType == TYPE_HEADER) {
                TextView tv = new TextView(c);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
                FrameLayout outer = cardOuter(c, false);
                outer.addView(tv, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                tv.setPadding(dp(14), dp(12), dp(14), dp(4));
                RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(outer) { };
                tv.setTag(h);
                outer.setTag(tv);
                RecyclerView.LayoutParams rlp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                outer.setLayoutParams(rlp);
                return h;
            }
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(10), dp(14), dp(10));

            ImageView thumb = new ImageView(c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
                }
            });
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(108), dp(64));
            thumbLp.rightMargin = dp(12);
            row.addView(thumb, thumbLp);

            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(c);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            TextView sub = new TextView(c);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            sub.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            sub.setPadding(0, dp(3), 0, 0);
            texts.addView(title);
            texts.addView(sub);
            row.addView(texts, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));

            TextView state = new TextView(c);
            state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            state.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            stLp.leftMargin = dp(8);
            row.addView(state, stLp);

            FrameLayout outer = cardOuter(c, true);
            outer.addView(row, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(outer) { };
            outer.setTag(new View[]{(View) thumb, title, sub, state});
            outer.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return h;
        }

        private FrameLayout cardOuter(Context c, boolean withCardBg) {
            FrameLayout outer = new FrameLayout(c);
            outer.setPadding(dp(10), dp(4), dp(10), dp(4));
            return outer;
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder vh, int position) {
            ViewGroup.LayoutParams lp = vh.itemView.getLayoutParams();
            if (!(lp instanceof RecyclerView.LayoutParams) || lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                vh.itemView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            FrameLayout outer = (FrameLayout) vh.itemView;
            int radius = dp(16);
            if (types.get(position).equals("header")) {
                ((TextView) outer.getTag()).setText((String) items.get(position));
                outer.getChildAt(0).setBackground(null);
                vh.itemView.setOnClickListener(null);
                return;
            }
            int bgColor = Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite), LiquidGramConfig.get().getRowAlphaIdle());
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(bgColor);
            bg.setCornerRadius(radius);

            View[] views = (View[]) outer.getTag();
            ImageView thumb = (ImageView) views[0];
            TextView title = (TextView) views[1];
            TextView sub = (TextView) views[2];
            TextView state = (TextView) views[3];

            outer.getChildAt(0).setBackground(bg);
            TypedValue out = new TypedValue();
            vh.itemView.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true);

            if (types.get(position).equals("action")) {
                thumb.setVisibility(View.GONE);
                title.setText("Очистить скачанный кэш видео");
                long mb = LiquidBuiltInWallpapers.getCachedVideosBytes() / (1024 * 1024);
                sub.setText("Сейчас в кэше: " + mb + " МБ (текущее видео докачается снова)");
                state.setText("Очистить");
                state.setTextColor(0xFFF45255);
                vh.itemView.setOnClickListener(v -> {
                    LiquidBuiltInWallpapers.clearVideoCache();
                    Toast.makeText(v.getContext(), "Кэш видео очищен", Toast.LENGTH_SHORT).show();
                    rebuild();
                });
                return;
            }

            thumb.setVisibility(View.VISIBLE);
            final LiquidBuiltInWallpapers.Item item = (LiquidBuiltInWallpapers.Item) items.get(position);
            thumb.setTag(item.id);
            android.graphics.Bitmap cachedThumb = LiquidBuiltInWallpapers.getThumbMemory(item.id);
            if (cachedThumb != null) {
                thumb.setImageBitmap(cachedThumb);
            } else {
                thumb.setBackgroundColor(Theme.multAlpha(item.tag.hashCode(), 0.35f) | 0xFF000000);
                thumb.setImageDrawable(null);
            }
            LiquidBuiltInWallpapers.loadThumb(item, (key, bmp) -> {
                if (bmp != null && key.equals(thumb.getTag())) {
                    thumb.setImageBitmap(bmp);
                }
            });

            title.setText(item.name);
            String status = LiquidBuiltInWallpapers.isVideoCached(item) ? "720p MP4 · скачано в кэш" : "720p MP4 · стриминг + кэширование";
            sub.setText(item.tag + " · " + status);

            String curUri = LiquidGramConfig.get().getWallpaperUri();
            boolean selected = "video".equals(LiquidGramConfig.get().getWallpaperType()) && item.videoUrl().equals(curUri);
            if (selected) {
                state.setText("✓");
                state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
                state.setTextColor(LiquidGramConfig.get().getAccentColor());
                bg.setStroke(dp(1.5f), LiquidGramConfig.get().getAccentColor());
            } else {
                state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                state.setText(LiquidBuiltInWallpapers.isVideoCached(item) ? "Офлайн" : "▶");
                state.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            }

            vh.itemView.setOnClickListener(v -> {
                LiquidBuiltInWallpapers.applyItem(item);
                LiquidWallpaperEngine.get().refreshAllWallpaperViews();
                Toast.makeText(v.getContext(), "Применены живые обои: " + item.name, Toast.LENGTH_SHORT).show();
                rebuild();
            });
        }
    }
}
