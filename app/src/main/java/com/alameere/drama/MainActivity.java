package com.alameere.drama;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Base {
    private FrameLayout content;
    private final List<TextView> tabs = new ArrayList<>();
    private Updater updater;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Runnable> homeRefreshers = new ArrayList<>();
    private View homeView;
    private GridPane krPane, latestPane;
    private Runnable heroTick;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        Ui.bars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Ui.INK);
        Ui.insets(root);
        setContentView(root);

        // header
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 6));
        root.addView(header);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.app_logo);
        header.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout brand = new LinearLayout(this); brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        TextView name = Ui.text(this, "الأميري دراما", 18, Ui.TEXT, true);
        name.setSingleLine(true);
        TextView sub = Ui.text(this, "مسلسلات وأفلام بجودة عالية", 11, Ui.ACCENT, false);
        brand.addView(name); brand.addView(sub);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView fresh = iconBtn("↻");
        Ui.click(fresh, v -> refreshNew());
        header.addView(fresh);
        TextView th = iconBtn("◐");
        Ui.click(th, v -> themeDialog());
        header.addView(th);
        TextView mode = iconBtn(Ui.tv(this) ? "📺" : "📱");
        Ui.click(mode, v -> modeDialog());
        header.addView(mode);
        TextView upd = iconBtn("⬇");
        Ui.click(upd, v -> updater.check(true));
        header.addView(upd);

        // search
        LinearLayout sr = new LinearLayout(this);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), 0);
        sr.setBackground(null);
        root.addView(sr);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 24), Ui.LINE, Ui.dp(this, 1)));
        box.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
        sr.addView(box, new LinearLayout.LayoutParams(-1, Ui.dp(this, 48)));
        TextView ic = Ui.text(this, "⌕", 20, Ui.MUTED, false);
        box.addView(ic);
        EditText search = new EditText(this);
        search.setSingleLine(true); search.setBackground(null);
        search.setTextColor(Ui.TEXT); search.setHintTextColor(Ui.HINT);
        search.setHint("ابحث عن مسلسل أو فيلم..."); search.setTextSize(14);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.addView(search, new LinearLayout.LayoutParams(0, -1, 1));
        TextView go = Ui.pill(this, "بحث", true);
        box.addView(go, new LinearLayout.LayoutParams(-2, Ui.dp(this, 38)));
        Runnable doSearch = () -> {
            String q = search.getText().toString().trim();
            if (q.isEmpty()) return;
            Nav.list(this, "نتائج: " + q, Data.K_SEARCH, q);
        };
        Ui.click(go, v -> doSearch.run());
        search.setOnEditorActionListener((v, id, e) -> { if (id == EditorInfo.IME_ACTION_SEARCH || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { doSearch.run(); return true; } return false; });

        // tabs
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 8));
        hs.addView(tabRow);
        root.addView(hs);
        String[] names = {"الرئيسية", "قرمزي التركي", "آخر الحلقات", "الأقسام"};
        for (int i = 0; i < names.length; i++) {
            TextView t = Ui.pill(this, names[i], i == 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(Ui.dp(this, 8));
            final int idx = i;
            Ui.click(t, v -> selectTab(idx));
            tabRow.addView(t, lp); tabs.add(t);
        }

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        selectTab(0);
        if (Ui.tv(this)) tabs.get(0).post(() -> tabs.get(0).requestFocus());

        updater = new Updater(this);
        updater.check(false);
    }

    private void themeDialog() {
        String cur = Ui.theme(this); int checked = 0;
        for (int i = 0; i < Ui.THEMES.length; i++) if (Ui.THEMES[i].equals(cur)) checked = i;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("المظهر")
                .setSingleChoiceItems(Ui.THEME_NAMES, checked, (d, w) -> {
                    d.dismiss();
                    if (!Ui.THEMES[w].equals(cur)) { Ui.setTheme(this, Ui.THEMES[w]); recreate(); }
                }).show();
    }

    private void modeDialog() {
        boolean tv = Ui.tv(this);
        String[] n = {"📱  وضع الجوال", "📺  وضع التلفزيون والرسيفر"};
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("طريقة العرض")
                .setSingleChoiceItems(n, tv ? 1 : 0, (d, w) -> {
                    d.dismiss();
                    if ((w == 1) != tv) { Ui.setTv(this, w == 1); recreate(); }
                }).show();
    }

    private TextView iconBtn(String s) {
        TextView b = Ui.text(this, s, 18, Ui.TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 21), Ui.LINE, Ui.dp(this, 1)));
        Ui.fg(b, Ui.ripple(Ui.dp(this, 21)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42));
        lp.setMarginStart(Ui.dp(this, 8));
        b.setLayoutParams(lp);
        return b;
    }

    private void selectTab(int i) {
        for (int k = 0; k < tabs.size(); k++) Ui.setActive(tabs.get(k), k == i);
        content.removeAllViews();
        switch (i) {
            case 0: if (homeView == null) homeView = buildHome(); content.addView(homeView); break;
            case 1: if (krPane == null) { krPane = new GridPane(this, Data.of(Data.K_KR_SERIES, null), false); krPane.reload(false); } content.addView(krPane.view); break;
            case 2: if (latestPane == null) { latestPane = new GridPane(this, Data.of(Data.K_KR_LATEST, null), false); latestPane.reload(false); } content.addView(latestPane.view); break;
            default: content.addView(buildCategories());
        }
    }

    /** "تحديث المضاف حديثاً": bypasses the one-week cache for the newest lists. */
    private void refreshNew() {
        Toast.makeText(this, "جاري تحديث المضاف حديثاً...", Toast.LENGTH_SHORT).show();
        for (Runnable r : homeRefreshers) r.run();
        if (krPane != null) krPane.reload(true);
        if (latestPane != null) latestPane.reload(true);
    }

    // ---------- home ----------
    private View buildHome() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 30));
        sv.addView(col);

        FrameLayout hero = buildHero();
        col.addView(hero);
        addRow(col, "آخر الحلقات", "قرمزي التركي", Data.K_KR_LATEST, null, true);
        addRow(col, "المسلسلات التركية", "قرمزي", Data.K_KR_SERIES, null, false);
        addRow(col, "المضاف حديثاً", "الأميري Movies", Data.K_MOV_LATEST, null, false);
        for (String c : Data.HOME_CATS) addRow(col, c, "الأميري Movies", Data.K_MOV_CAT, c, false);
        return sv;
    }

    private final List<Item> heroItems = new ArrayList<>();
    private int heroIdx = 0;
    private ImageView heroImg;
    private TextView heroTitle, heroBadge;
    private LinearLayout heroDots;

    private FrameLayout buildHero() {
        FrameLayout f = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.tv(this) ? 250 : 230));
        lp.setMargins(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 10));
        f.setLayoutParams(lp);
        f.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 20), 0, 0));
        f.setClipToOutline(true);
        Ui.fg(f, Ui.ripple(Ui.dp(this, 20)));
        heroImg = new ImageView(this); heroImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(heroImg, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(Ui.grad(0xF5090B10, 0x10090B10, GradientDrawable.Orientation.BOTTOM_TOP));
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 14));
        heroBadge = Ui.text(this, "جديد", 11, Ui.DARK, true);
        heroBadge.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
        heroBadge.setBackground(Ui.round(Ui.GOLD, Ui.dp(this, 8), 0, 0));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); info.addView(heroBadge, bl);
        heroTitle = Ui.text(this, "", 22, Ui.WHITE, true);
        heroTitle.setShadowLayer(8, 0, 2, 0xFF000000);
        heroTitle.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        info.addView(heroTitle);
        LinearLayout bottom = new LinearLayout(this); bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView watch = Ui.pill(this, "▶  شاهد الآن", true);
        bottom.addView(watch);
        View sp = new View(this); bottom.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        heroDots = new LinearLayout(this); bottom.addView(heroDots);
        info.addView(bottom);
        f.addView(info, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        View.OnClickListener open = v -> { if (!heroItems.isEmpty()) Nav.open(this, heroItems.get(heroIdx)); };
        Ui.click(f, open); Ui.click(watch, open);
        return f;
    }

    private void setHero(List<Item> l) {
        heroItems.clear();
        for (int i = 0; i < Math.min(6, l.size()); i++) heroItems.add(l.get(i));
        heroDots.removeAllViews();
        for (int i = 0; i < heroItems.size(); i++) {
            View d = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7));
            lp.setMarginStart(Ui.dp(this, 4)); heroDots.addView(d, lp);
        }
        heroIdx = 0; showHero();
        if (heroTick != null) ui.removeCallbacks(heroTick);
        heroTick = new Runnable() { @Override public void run() {
            if (!heroItems.isEmpty()) { heroIdx = (heroIdx + 1) % heroItems.size(); showHero(); }
            ui.postDelayed(this, 5000);
        }};
        ui.postDelayed(heroTick, 5000);
    }

    private void showHero() {
        if (heroItems.isEmpty()) return;
        Item it = heroItems.get(heroIdx);
        heroImg.setAlpha(0.3f); heroImg.animate().alpha(1f).setDuration(500).start();
        Ui.image(heroImg, it.image);
        heroTitle.setText(Item.clean(it.title));
        heroBadge.setText(it.badge.isEmpty() ? "جديد" : it.badge);
        for (int i = 0; i < heroDots.getChildCount(); i++)
            heroDots.getChildAt(i).setBackground(Ui.round(i == heroIdx ? Ui.GOLD : 0x66FFFFFF, Ui.dp(this, 4), 0, 0));
    }

    private void addRow(LinearLayout col, String title, String source, String kind, String arg, boolean feedsHero) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 4));
        View bar = new View(this); bar.setBackground(Ui.round(Ui.CRIMSON, Ui.dp(this, 2), 0, 0));
        head.addView(bar, new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 20)));
        LinearLayout tt = new LinearLayout(this); tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        tt.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        tt.addView(Ui.text(this, source, 10, Ui.MUTED, false));
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView all = Ui.text(this, "عرض الكل ‹", 12, Ui.ACCENT, true);
        all.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        Ui.click(all, v -> Nav.list(this, title, kind, arg));
        head.addView(all);
        col.addView(head);

        FrameLayout holder = new FrameLayout(this);
        col.addView(holder, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.tv(this) ? 240 : 196)));
        RecyclerView rv = new RecyclerView(this);
        rv.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        rv.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        rv.setClipToPadding(false);
        PosterAdapter ad = new PosterAdapter(Ui.tv(this) ? 142 : 118, it -> Nav.open(this, it));
        rv.setAdapter(ad);
        holder.addView(rv, new FrameLayout.LayoutParams(-1, -1));
        ProgressBar spin = new ProgressBar(this);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.CRIMSON));
        holder.addView(spin, new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), Gravity.CENTER));
        TextView err = Ui.text(this, "", 12, Ui.MUTED, false);
        err.setGravity(Gravity.CENTER); err.setVisibility(View.GONE);
        holder.addView(err, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        Data.Loader loader = Data.of(kind, arg);
        final boolean[] forceNext = {false};
        Runnable load = new Runnable() { @Override public void run() {
            boolean force = forceNext[0]; forceNext[0] = false;
            spin.setVisibility(ad.getItemCount() == 0 ? View.VISIBLE : View.GONE);
            err.setVisibility(View.GONE);
            Api.IO.execute(() -> {
                try {
                    List<Item> l = loader.load(1, force);
                    List<Item> cut = new ArrayList<>(l.subList(0, Math.min(20, l.size())));
                    runOnUiThread(() -> {
                        spin.setVisibility(View.GONE); ad.set(cut);
                        if (feedsHero) setHero(cut);
                        if (cut.isEmpty()) { err.setText("لا يوجد محتوى حالياً"); err.setVisibility(View.VISIBLE); }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        spin.setVisibility(View.GONE);
                        if (ad.getItemCount() == 0) { err.setText("تعذر التحميل — اضغط لإعادة المحاولة"); err.setVisibility(View.VISIBLE); }
                    });
                }
            });
        }};
        Ui.click(err, v -> load.run());
        homeRefreshers.add(() -> { forceNext[0] = true; load.run(); });
        load.run();
    }

    // ---------- categories ----------
    private View buildCategories() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 30));
        sv.addView(col);
        TextView loading = Ui.text(this, "جاري تحميل الأقسام...", 13, Ui.MUTED, false);
        col.addView(loading);
        Api.IO.execute(() -> {
            List<String> names = new ArrayList<>();
            try {
                Object o = Api.json(Api.get(Api.MOV + "?action=categories", false));
                JSONArray a = o instanceof JSONArray ? (JSONArray) o : new JSONArray();
                for (int i = 0; i < a.length(); i++) { JSONObject j = a.optJSONObject(i); if (j != null) names.add(j.optString("name")); }
            } catch (Exception ignored) {}
            if (names.isEmpty()) for (String c : Data.HOME_CATS) names.add(c);
            runOnUiThread(() -> {
                col.removeView(loading);
                LinearLayout row = null;
                for (int i = 0; i < names.size(); i++) {
                    if (i % 2 == 0) { row = new LinearLayout(this); col.addView(row); }
                    String n = names.get(i);
                    TextView t = Ui.text(this, (n.startsWith("افلام") ? "🎬  " : "📺  ") + n, 14, Ui.TEXT, true);
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
                    t.setBackground(Ui.grad(Ui.SURFACE2, Ui.CAT_END, GradientDrawable.Orientation.RIGHT_LEFT));
                    ((GradientDrawable) t.getBackground()).setCornerRadius(Ui.dp(this, 16));
                    Ui.fg(t, Ui.ripple(Ui.dp(this, 16)));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1);
                    lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
                    Ui.click(t, v -> Nav.list(this, n, Data.K_MOV_CAT, n));
                    row.addView(t, lp);
                }
                if (names.size() % 2 == 1 && row != null) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            });
        });
        return sv;
    }

    @Override protected void onResume() { super.onResume(); if (updater != null) updater.resume(); }
    @Override protected void onDestroy() { super.onDestroy(); ui.removeCallbacksAndMessages(null); }
}
