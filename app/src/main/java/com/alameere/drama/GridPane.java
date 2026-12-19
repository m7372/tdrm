package com.alameere.drama;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

/** Poster grid with paging, loading, empty and error states. */
public class GridPane {
    public final FrameLayout view;
    private final Activity a;
    private final Data.Loader loader;
    private final boolean paged;
    private final PosterAdapter ad;
    private final TextView msg;
    private final ProgressBar spin;
    private int page = 1;
    private boolean loading, end;

    public GridPane(Activity a, Data.Loader loader, boolean paged) {
        this.a = a; this.loader = loader; this.paged = paged;
        view = new FrameLayout(a);
        RecyclerView rv = new RecyclerView(a);
        int widthDp = (int) (a.getResources().getDisplayMetrics().widthPixels / a.getResources().getDisplayMetrics().density);
        int span = Math.max(3, widthDp / 125);
        GridLayoutManager glm = new GridLayoutManager(a, span);
        rv.setLayoutManager(glm);
        rv.setPadding(Ui.dp(a, 9), Ui.dp(a, 4), Ui.dp(a, 9), Ui.dp(a, 24));
        rv.setClipToPadding(false);
        ad = new PosterAdapter(0, it -> Nav.open(a, it));
        rv.setAdapter(ad);
        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView r, int dx, int dy) {
                if (GridPane.this.paged && !loading && !end && glm.findLastVisibleItemPosition() >= ad.getItemCount() - 6) load(false);
            }
        });
        view.addView(rv, new FrameLayout.LayoutParams(-1, -1));
        spin = new ProgressBar(a);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.CRIMSON));
        view.addView(spin, new FrameLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44), Gravity.CENTER));
        msg = Ui.text(a, "", 14, Ui.MUTED, false);
        msg.setGravity(Gravity.CENTER); msg.setPadding(Ui.dp(a, 30), 0, Ui.dp(a, 30), 0);
        msg.setVisibility(View.GONE);
        msg.setOnClickListener(v -> reload(false));
        view.addView(msg, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    }

    public void reload(boolean force) {
        page = 1; end = false; ad.set(java.util.Collections.emptyList());
        load(force);
    }

    private void load(boolean force) {
        loading = true;
        msg.setVisibility(View.GONE);
        if (ad.getItemCount() == 0) spin.setVisibility(View.VISIBLE);
        final int p = page;
        Api.IO.execute(() -> {
            try {
                List<Item> l = loader.load(p, force);
                a.runOnUiThread(() -> {
                    loading = false; spin.setVisibility(View.GONE);
                    if (l.isEmpty()) end = true;
                    if (p == 1) ad.set(l); else ad.add(l);
                    page = p + 1;
                    if (ad.getItemCount() == 0) { msg.setText("لا توجد نتائج"); msg.setVisibility(View.VISIBLE); }
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    loading = false; spin.setVisibility(View.GONE);
                    if (ad.getItemCount() == 0) {
                        msg.setText("تعذر التحميل\n" + e.getMessage() + "\n\nاضغط لإعادة المحاولة");
                        msg.setVisibility(View.VISIBLE);
                    } else end = true;
                });
            }
        });
    }
}
