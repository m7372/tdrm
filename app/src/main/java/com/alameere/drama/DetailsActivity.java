package com.alameere.drama;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DetailsActivity extends Base {
    private Item item;
    private JSONObject raw;
    private LinearLayout col, chips, episodes;
    private TextView titleTv, metaTv, storyTv, castTv, epHead, playBtn;
    private ImageView poster, backdrop;
    private ProgressBar spin;
    private final List<TextView> chipViews = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        Ui.bars(this);
        item = Item.from(getIntent());
        try { raw = new JSONObject(item.raw); } catch (Exception e) { raw = new JSONObject(); }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.INK);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Ui.insets(root);
        setContentView(root);
        ScrollView sv = new ScrollView(this);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, Ui.dp(this, 40));
        sv.addView(col);

        // backdrop with poster on top
        FrameLayout top = new FrameLayout(this);
        col.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 300)));
        backdrop = new ImageView(this); backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP); backdrop.setAlpha(0.45f);
        top.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(Ui.grad(Ui.INK, 0x30090B10, GradientDrawable.Orientation.BOTTOM_TOP));
        top.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        poster = new ImageView(this); poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 16), 0, 0));
        poster.setClipToOutline(true); poster.setElevation(Ui.dp(this, 10));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 225), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        pl.bottomMargin = Ui.dp(this, 8);
        top.addView(poster, pl);
        TextView back = Ui.text(this, "→", 20, Ui.WHITE, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Ui.round(0x99090B10, Ui.dp(this, 20), 0x44FFFFFF, Ui.dp(this, 1)));
        Ui.click(back, v -> finish());
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40), Gravity.TOP | Gravity.START);
        bl.setMargins(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), 0);
        top.addView(back, bl);
        Ui.image(backdrop, item.image); Ui.image(poster, item.image);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), 0);
        col.addView(body);
        titleTv = Ui.text(this, Item.clean(item.title), 22, Ui.TEXT, true);
        titleTv.setGravity(Gravity.CENTER);
        body.addView(titleTv, new LinearLayout.LayoutParams(-1, -2));
        metaTv = Ui.text(this, "", 12, Ui.ACCENT, true);
        metaTv.setGravity(Gravity.CENTER); metaTv.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        body.addView(metaTv, new LinearLayout.LayoutParams(-1, -2));
        playBtn = Ui.pill(this, "▶  تشغيل", true);
        playBtn.setTextSize(15);
        playBtn.setVisibility(View.GONE);
        body.addView(playBtn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 50)));
        storyTv = Ui.text(this, "", 13, 0xFFCDD2DB, false);
        storyTv.setLineSpacing(0, 1.35f); storyTv.setPadding(0, Ui.dp(this, 14), 0, 0);
        body.addView(storyTv);
        castTv = Ui.text(this, "", 12, Ui.MUTED, false);
        castTv.setPadding(0, Ui.dp(this, 10), 0, 0);
        body.addView(castTv);

        LinearLayout eh = new LinearLayout(this); eh.setGravity(Gravity.CENTER_VERTICAL);
        eh.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 8));
        View bar = new View(this); bar.setBackground(Ui.round(Ui.CRIMSON, Ui.dp(this, 2), 0, 0));
        eh.addView(bar, new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 20)));
        epHead = Ui.text(this, "الحلقات", 17, Ui.TEXT, true);
        epHead.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        eh.addView(epHead, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ref = Ui.text(this, "↻ تحديث", 12, Ui.ACCENT, true);
        ref.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        Ui.click(ref, v -> load(true));
        eh.addView(ref);
        body.addView(eh);
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this); hs.addView(chips);
        body.addView(hs);
        spin = new ProgressBar(this);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.CRIMSON));
        body.addView(spin, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
        episodes = new LinearLayout(this); episodes.setOrientation(LinearLayout.VERTICAL);
        body.addView(episodes);

        load(false);
    }

    private void load(boolean force) {
        if (Item.KR_SERIES.equals(item.type)) loadKr(force); else loadMov(force);
    }

    // ---------- Turkish (قرمزي) ----------
    private void loadKr(boolean force) {
        spin.setVisibility(View.VISIBLE);
        Api.IO.execute(() -> {
            try {
                JSONObject d = Api.obj(Api.get(Api.KR + "series.php?id=" + Api.enc(item.id), force));
                runOnUiThread(() -> {
                    spin.setVisibility(View.GONE);
                    String cover = d.optString("cover");
                    if (!cover.isEmpty()) { Ui.image(poster, cover); Ui.image(backdrop, cover); }
                    storyTv.setText(d.optString("story").replace("\r", "").trim());
                    JSONArray ac = d.optJSONArray("actors");
                    if (ac != null && ac.length() > 0) {
                        StringBuilder s = new StringBuilder("البطولة: ");
                        for (int i = 0; i < ac.length(); i++) {
                            String n = ac.optString(i).replace("،", "").trim();
                            if (n.isEmpty()) continue;
                            if (i > 0) s.append(" • ");
                            s.append(n);
                        }
                        castTv.setText(s);
                    }
                    JSONArray eps = d.optJSONArray("episodes");
                    List<String[]> list = new ArrayList<>();
                    if (eps != null) for (int i = 0; i < eps.length(); i++) {
                        JSONObject e = eps.optJSONObject(i); if (e == null) continue;
                        list.add(new String[]{e.optString("id"), e.optString("episode_number", String.valueOf(i + 1))});
                    }
                    Collections.sort(list, (a, b) -> num(a[1]) - num(b[1]));
                    metaTv.setText("مسلسل تركي • " + list.size() + " حلقة");
                    epHead.setText("الحلقات (" + list.size() + ")");
                    if (!list.isEmpty()) {
                        String[] last = list.get(list.size() - 1);
                        playBtn.setText("▶  شاهد آخر حلقة (" + last[1] + ")");
                        playBtn.setVisibility(View.VISIBLE);
                        Ui.click(playBtn, v -> Nav.playKr(this, last[0], Item.clean(item.title) + " • الحلقة " + last[1], krCtx(list)));
                    }
                    renderEpisodes(list, (id, n, slug) -> Nav.playKr(this, id, Item.clean(item.title) + " • الحلقة " + n, krCtx(list)));
                });
            } catch (Exception e) { fail(e); }
        });
    }

    // ---------- Movies source ----------
    private void loadMov(boolean force) {
        JSONObject meta = raw.optJSONObject("meta");
        JSONObject terms = raw.optJSONObject("terms");
        if (meta != null) storyTv.setText(meta.optString("story"));
        List<String> m = new ArrayList<>();
        if (terms != null) for (String k : new String[]{"category", "genre", "release-year", "quality"}) {
            JSONArray a = terms.optJSONArray(k);
            if (a != null && a.length() > 0) m.add(a.optJSONObject(0).optString("name"));
        }
        if (meta != null && !meta.optString("imdbRating").isEmpty()) m.add("IMDb " + meta.optString("imdbRating"));
        metaTv.setText(android.text.TextUtils.join(" • ", m));
        playBtn.setVisibility(View.VISIBLE);
        playBtn.setText(meta != null && !meta.optString("number").isEmpty() ? "▶  تشغيل الحلقة " + meta.optString("number") : "▶  تشغيل");
        Ui.click(playBtn, v -> Nav.playMov(this, item.id, raw.optString("wecima_slug"), Item.clean(item.title), movCtx));

        String seriesSlug = raw.optString("series_slug", raw.optString("serienameslug"));
        String seasonSlug = raw.optString("season_slug");
        if (seriesSlug.isEmpty() && seasonSlug.isEmpty()) {
            spin.setVisibility(View.GONE); epHead.setVisibility(View.GONE);
            ((View) epHead.getParent()).setVisibility(View.GONE);
            return;
        }
        JSONObject si = raw.optJSONObject("series_info");
        if (si != null && !si.optString("name").isEmpty()) titleTv.setText(Item.clean(si.optString("name")));
        spin.setVisibility(View.VISIBLE);
        Api.IO.execute(() -> {
            List<String[]> seasons = new ArrayList<>();
            try {
                if (!seriesSlug.isEmpty()) {
                    Object o = Api.json(Api.get(Api.MOV + "?action=seasons&series_slug=" + Api.enc(seriesSlug), force));
                    JSONArray a = o instanceof JSONArray ? (JSONArray) o : (o instanceof JSONObject ? ((JSONObject) o).optJSONArray("data") : null);
                    if (a != null) for (int i = 0; i < a.length(); i++) {
                        JSONObject s = a.optJSONObject(i); if (s == null) continue;
                        seasons.add(new String[]{s.optString("slug"), s.optString("name", "الموسم " + (i + 1))});
                    }
                }
            } catch (Exception ignored) {}
            if (seasons.isEmpty() && !seasonSlug.isEmpty()) seasons.add(new String[]{seasonSlug, "الحلقات"});
            runOnUiThread(() -> {
                chips.removeAllViews(); chipViews.clear();
                int sel = seasons.size() - 1;
                for (int i = 0; i < seasons.size(); i++) if (seasons.get(i)[0].equals(seasonSlug)) sel = i;
                if (seasons.size() > 1) for (int i = 0; i < seasons.size(); i++) {
                    String[] s = seasons.get(i);
                    TextView c = Ui.pill(this, s[1], false);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                    lp.setMarginEnd(Ui.dp(this, 8)); lp.bottomMargin = Ui.dp(this, 10);
                    final int idx = i;
                    Ui.click(c, v -> selectSeason(seasons, idx, false));
                    chips.addView(c, lp); chipViews.add(c);
                }
                if (seasons.isEmpty()) { spin.setVisibility(View.GONE); return; }
                selectSeason(seasons, sel, force);
            });
        });
    }

    private JSONObject movCtx;

    private JSONObject krCtx(List<String[]> list) {
        try {
            JSONArray eps = new JSONArray();
            for (String[] e : list) eps.put(new JSONObject().put("id", e[0]).put("n", e[1]));
            return new JSONObject().put("src", "kr").put("series", Item.clean(item.title)).put("eps", eps);
        } catch (Exception e) { return null; }
    }

    private void selectSeason(List<String[]> seasons, int idx, boolean force) {
        for (int i = 0; i < chipViews.size(); i++) Ui.setActive(chipViews.get(i), i == idx);
        String slug = seasons.get(idx)[0];
        episodes.removeAllViews();
        spin.setVisibility(View.VISIBLE);
        Api.IO.execute(() -> {
            try {
                JSONArray eps = Nav.movSeasonEpisodes(slug, force);
                List<String[]> list = new ArrayList<>();
                for (int i = 0; i < eps.length(); i++) list.add(new String[]{eps.getJSONObject(i).optString("id"),
                        eps.getJSONObject(i).optString("n"), eps.getJSONObject(i).optString("slug")});
                JSONArray ss = new JSONArray();
                for (String[] x : seasons) ss.put(new JSONObject().put("slug", x[0]).put("name", x[1]));
                String series = Item.clean(titleTv.getText().toString());
                JSONObject ctx = new JSONObject().put("src", "mov").put("series", series).put("seasons", ss).put("season", idx).put("eps", eps);
                String sName = seasons.get(idx)[1];
                runOnUiThread(() -> {
                    movCtx = ctx;
                    spin.setVisibility(View.GONE);
                    epHead.setText("الحلقات (" + list.size() + ")");
                    renderEpisodes(list, (id, n, epSlug) -> Nav.playMov(this, id, epSlug, series + " • " + sName + " • الحلقة " + n, ctx));
                });
            } catch (Exception e) { fail(e); }
        });
    }

    interface EpClick { void on(String id, String number, String slug); }

    private void renderEpisodes(List<String[]> list, EpClick click) {
        episodes.removeAllViews();
        if (list.isEmpty()) {
            TextView t = Ui.text(this, "لا توجد حلقات بعد", 13, Ui.MUTED, false);
            t.setGravity(Gravity.CENTER); t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 20));
            episodes.addView(t); return;
        }
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        int per = Math.max(4, (widthDp - 36) / 82);
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % per == 0) { row = new LinearLayout(this); episodes.addView(row); }
            String[] e = list.get(i);
            boolean newest = i == list.size() - 1;
            TextView t = Ui.text(this, "الحلقة\n" + e[1], 13, Ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(newest ? Ui.round(Ui.NEW_BG, Ui.dp(this, 14), Ui.GOLD, Ui.dp(this, 1))
                    : Ui.round(Ui.SURFACE2, Ui.dp(this, 14), Ui.LINE, Ui.dp(this, 1)));
            Ui.fg(t, Ui.ripple(Ui.dp(this, 14)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1);
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            Ui.click(t, v -> click.on(e[0], e[1], e.length > 2 ? e[2] : ""));
            row.addView(t, lp);
        }
        int rest = list.size() % per;
        if (rest != 0 && row != null) for (int k = rest; k < per; k++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1);
            lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            row.addView(new View(this), lp);
        }
    }

    private void fail(Exception e) {
        runOnUiThread(() -> {
            spin.setVisibility(View.GONE);
            episodes.removeAllViews();
            TextView t = Ui.text(this, "تعذر التحميل: " + e.getMessage() + "\nاضغط لإعادة المحاولة", 13, Ui.MUTED, false);
            t.setGravity(Gravity.CENTER); t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 20));
            Ui.click(t, v -> load(false));
            episodes.addView(t);
        });
    }

    private static int num(String s) { return Nav.num(s); }
}
