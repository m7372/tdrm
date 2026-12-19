package com.alameere.drama;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.signature.ObjectKey;

public final class Ui {
    public static final int INK = 0xFF090B10, SURFACE = 0xFF121620, SURFACE2 = 0xFF1A2030, LINE = 0xFF2A3142,
            CRIMSON = 0xFFB51F36, CRIMSON_D = 0xFF7D1426, GOLD = 0xFFE6B85C, MUTED = 0xFFA7AFBC, WHITE = 0xFFFFFFFF;

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static GradientDrawable round(int color, float r, int stroke, int strokeW) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(r);
        if (stroke != 0) d.setStroke(strokeW, stroke);
        return d;
    }

    public static GradientDrawable grad(int start, int end, GradientDrawable.Orientation o) {
        return new GradientDrawable(o, new int[]{start, end});
    }

    public static RippleDrawable ripple(float r) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, round(0xFFFFFFFF, r, 0, 0));
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        return t;
    }

    public static TextView pill(Context c, String s, boolean active) {
        TextView t = text(c, s, 13, WHITE, true);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        setActive(t, active);
        t.setForeground(ripple(dp(c, 22)));
        return t;
    }

    public static void setActive(TextView t, boolean active) {
        Context c = t.getContext();
        t.setBackground(active
                ? grad(CRIMSON, CRIMSON_D, GradientDrawable.Orientation.TOP_BOTTOM)
                : round(SURFACE2, dp(c, 22), LINE, dp(c, 1)));
        if (active) ((GradientDrawable) t.getBackground()).setCornerRadius(dp(c, 22));
        t.setTextColor(active ? WHITE : 0xFFD8DCE4);
    }

    public static ObjectKey weekKey() { return new ObjectKey(System.currentTimeMillis() / Api.WEEK); }

    public static void image(ImageView v, String url) {
        if (url == null || url.isEmpty()) { v.setImageDrawable(new ColorDrawable(SURFACE2)); return; }
        Glide.with(v).load(url).signature(weekKey()).placeholder(new ColorDrawable(SURFACE2))
                .error(new ColorDrawable(SURFACE2)).centerCrop()
                .transition(DrawableTransitionOptions.withCrossFade(250)).into(v);
    }

    /** Pads the view by the system bars so content is not hidden under them (edge-to-edge on Android 15). */
    public static void insets(View v) {
        ViewCompat.setOnApplyWindowInsetsListener(v, (view, w) -> {
            Insets b = w.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(b.left, b.top, b.right, b.bottom);
            return w;
        });
    }

    public static void bars(Activity a) {
        a.getWindow().setStatusBarColor(INK);
        a.getWindow().setNavigationBarColor(INK);
    }
}
