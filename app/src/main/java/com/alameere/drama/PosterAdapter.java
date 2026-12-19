package com.alameere.drama;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class PosterAdapter extends RecyclerView.Adapter<PosterAdapter.VH> {
    public interface OnClick { void on(Item item); }

    public final List<Item> items = new ArrayList<>();
    private final OnClick click;
    private final int fixedWidthDp; // 0 = fill grid cell

    public PosterAdapter(int fixedWidthDp, OnClick click) { this.fixedWidthDp = fixedWidthDp; this.click = click; }

    public void set(List<Item> l) { items.clear(); items.addAll(l); notifyDataSetChanged(); }
    public void add(List<Item> l) { int s = items.size(); items.addAll(l); notifyItemRangeInserted(s, l.size()); }

    /** FrameLayout that keeps a 2:3 poster ratio. */
    static class PosterFrame extends FrameLayout {
        PosterFrame(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(width * 3 / 2, MeasureSpec.EXACTLY));
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView img; TextView title, badge, ribbon;
        VH(View v) { super(v); }
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context c = parent.getContext();
        int r = Ui.dp(c, 14);
        PosterFrame card = new PosterFrame(c);
        card.setBackground(Ui.round(Ui.SURFACE2, r, 0, 0));
        card.setClipToOutline(true);
        card.setForeground(Ui.ripple(r));
        card.setElevation(Ui.dp(c, 3));
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(fixedWidthDp > 0 ? Ui.dp(c, fixedWidthDp) : -1, -2);
        int m = Ui.dp(c, 5); lp.setMargins(m, m, m, m);
        card.setLayoutParams(lp);

        VH h = new VH(card);
        h.img = new ImageView(c); h.img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(h.img, new FrameLayout.LayoutParams(-1, -1));

        View shade = new View(c);
        shade.setBackground(Ui.grad(0xF2090B10, 0x00090B10, GradientDrawable.Orientation.BOTTOM_TOP));
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-1, -1); card.addView(shade, sl);

        h.title = Ui.text(c, "", 12, Ui.WHITE, true);
        h.title.setMaxLines(2); h.title.setEllipsize(TextUtils.TruncateAt.END);
        h.title.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), Ui.dp(c, 8));
        h.title.setShadowLayer(6, 0, 1, 0xFF000000);
        card.addView(h.title, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        h.badge = Ui.text(c, "", 10, Ui.INK, true);
        h.badge.setPadding(Ui.dp(c, 7), Ui.dp(c, 2), Ui.dp(c, 7), Ui.dp(c, 2));
        h.badge.setBackground(Ui.round(Ui.GOLD, Ui.dp(c, 8), 0, 0));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        bl.setMargins(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), 0); card.addView(h.badge, bl);

        h.ribbon = Ui.text(c, "", 10, Ui.WHITE, true);
        h.ribbon.setPadding(Ui.dp(c, 7), Ui.dp(c, 2), Ui.dp(c, 7), Ui.dp(c, 2));
        h.ribbon.setBackground(Ui.round(Ui.CRIMSON, Ui.dp(c, 8), 0, 0));
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        rl.setMargins(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), 0); card.addView(h.ribbon, rl);
        return h;
    }

    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        Item it = items.get(pos);
        h.title.setText(Item.clean(it.title));
        h.badge.setText(it.badge); h.badge.setVisibility(it.badge == null || it.badge.isEmpty() ? View.GONE : View.VISIBLE);
        h.ribbon.setText(it.ribbon); h.ribbon.setVisibility(it.ribbon == null || it.ribbon.isEmpty() ? View.GONE : View.VISIBLE);
        Ui.image(h.img, it.image);
        h.itemView.setOnClickListener(v -> click.on(it));
    }

    @Override public int getItemCount() { return items.size(); }
}
