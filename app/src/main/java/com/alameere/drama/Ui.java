package com.alameere.drama;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.UiModeManager;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import com.bumptech.glide.load.DecodeFormat;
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
    public static final int CRIMSON = 0xFFB51F36, CRIMSON_D = 0xFF7D1426, GOLD = 0xFFE6B85C, WHITE = 0xFFFFFFFF, DARK = 0xFF090B10;
    /** Theme colours: set by applyTheme() for the dark, dim or light look. */
    public static int INK, SURFACE, SURFACE2, LINE, MUTED, TEXT, CHIP_TEXT, HINT, ACCENT, CAT_END, NEW_BG;
    public static boolean light;
    public static int gen = 0; // bumped when theme or TV mode changes, so open screens rebuild
    public static final String[] THEMES = {"dark", "dim", "light"};
    public static final String[] THEME_NAMES = {"🌑  الوضع المظلم", "🌗  الوضع العاتم", "☀️  الوضع المضيء"};

    public static String theme(Context c) { return prefs(c).getString("theme", "dark"); }

    public static void setTheme(Context c, String t) { prefs(c).edit().putString("theme", t).apply(); applyTheme(c); gen++; }

    public static void applyTheme(Context c) {
        String t = theme(c);
        light = "light".equals(t);
        if ("dim".equals(t)) {
            INK = 0xFF1B2230; SURFACE = 0xFF232B3B; SURFACE2 = 0xFF2B3446; LINE = 0xFF3B465B; MUTED = 0xFFA6B0C0;
            TEXT = WHITE; CHIP_TEXT = 0xFFDDE2EA; HINT = 0xFF8792A4; ACCENT = GOLD; CAT_END = 0xFF3A2C3E; NEW_BG = 0xFF3A2A30;
        } else if (light) {
            INK = 0xFFF2F3F6; SURFACE = 0xFFFFFFFF; SURFACE2 = 0xFFFFFFFF; LINE = 0xFFDADFE7; MUTED = 0xFF5C6574;
            TEXT = 0xFF12151C; CHIP_TEXT = 0xFF2A2F3A; HINT = 0xFF8A93A3; ACCENT = 0xFF9C6B12; CAT_END = 0xFFFBEAEE; NEW_BG = 0xFFFFF4DE;
        } else {
            INK = 0xFF090B10; SURFACE = 0xFF121620; SURFACE2 = 0xFF1A2030; LINE = 0xFF2A3142; MUTED = 0xFFA7AFBC;
            TEXT = WHITE; CHIP_TEXT = 0xFFD8DCE4; HINT = 0xFF7B8394; ACCENT = GOLD; CAT_END = 0xFF241A26; NEW_BG = 0xFF2A1A20;
        }
    }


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
        fg(t, ripple(dp(c, 22)));
        return t;
    }

    public static void setActive(TextView t, boolean active) {
        Context c = t.getContext();
        t.setBackground(active
                ? grad(CRIMSON, CRIMSON_D, GradientDrawable.Orientation.TOP_BOTTOM)
                : round(SURFACE2, dp(c, 22), LINE, dp(c, 1)));
        if (active) ((GradientDrawable) t.getBackground()).setCornerRadius(dp(c, 22));
        t.setTextColor(active ? WHITE : CHIP_TEXT);
    }

    // ---------- TV / phone mode ----------
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ui", Context.MODE_PRIVATE); }

    /** True when the device looks like a TV or receiver (TV ui mode or no touchscreen). */
    public static boolean looksLikeTv(Context c) {
        UiModeManager um = (UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
        if (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        PackageManager pm = c.getPackageManager();
        return pm.hasSystemFeature("android.software.leanback") || !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
    }

    /** TV mode: user's choice, otherwise detected from the device. */
    public static boolean tv(Context c) {
        String m = prefs(c).getString("mode", "");
        if ("tv".equals(m)) return true;
        if ("phone".equals(m)) return false;
        return looksLikeTv(c);
    }

    public static void setTv(Context c, boolean on) { prefs(c).edit().putString("mode", on ? "tv" : "phone").apply(); gen++; }

    public static boolean lowRam(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        return am != null && (am.isLowRamDevice() || am.getMemoryClass() <= 128);
    }

    /** Per-screen setup: landscape in TV mode, and a gold focus ring for remote/mouse navigation. */
    public static void screen(Activity a) {
        if (INK == 0) applyTheme(a);
        if (!(a instanceof PlayerActivity) && !(a instanceof WebPlayerActivity))
            a.setRequestedOrientation(tv(a) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        a.getWindow().setBackgroundDrawable(new ColorDrawable(INK));
        a.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((o, n) -> { ring(o, false); ring(n, true); });
    }

    /** Clickable + reachable with the remote (D-pad) + highlighted under the mouse. */
    public static void click(View v, View.OnClickListener l) {
        v.setOnClickListener(l);
        v.setFocusable(true);
        v.setOnHoverListener((x, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) ring(x, true);
            else if (e.getAction() == MotionEvent.ACTION_HOVER_EXIT && !x.isFocused()) ring(x, false);
            return false;
        });
    }

    private static void ring(View v, boolean on) {
        if (v == null || v instanceof androidx.recyclerview.widget.RecyclerView || v instanceof android.widget.ScrollView
                || v instanceof android.widget.HorizontalScrollView || v instanceof android.webkit.WebView) return;
        Object old = v.getTag(R.id.focus_ring);
        if (old instanceof Drawable) { v.getOverlay().remove((Drawable) old); v.setTag(R.id.focus_ring, null); }
        if (on && v.getWidth() > 0) {
            Context c = v.getContext();
            GradientDrawable g = round(0x1FFFFFFF, dp(c, 14), GOLD, dp(c, 3));
            g.setBounds(0, 0, v.getWidth(), v.getHeight());
            v.getOverlay().add(g);
            v.setTag(R.id.focus_ring, g);
            v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start();
        } else {
            v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
        }
    }

    /** View.setForeground needs Android 6 for non-FrameLayout views. */
    public static void fg(View v, Drawable d) {
        if (Build.VERSION.SDK_INT >= 23) v.setForeground(d);
        else if (v instanceof FrameLayout) ((FrameLayout) v).setForeground(d);
    }

    public static ObjectKey weekKey() { return new ObjectKey(System.currentTimeMillis() / Api.WEEK); }

    public static void image(ImageView v, String url) {
        if (url == null || url.isEmpty()) { v.setImageDrawable(new ColorDrawable(SURFACE2)); return; }
        com.bumptech.glide.RequestBuilder<Drawable> rb = Glide.with(v).load(url);
        if (lowRam(v.getContext())) rb = rb.format(DecodeFormat.PREFER_RGB_565);
        rb.signature(weekKey()).placeholder(new ColorDrawable(SURFACE2))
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
        if (Build.VERSION.SDK_INT >= 23) {
            View d = a.getWindow().getDecorView();
            int f = d.getSystemUiVisibility();
            f = light ? (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            if (Build.VERSION.SDK_INT >= 26) f = light ? (f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            d.setSystemUiVisibility(f);
        }
    }
}
