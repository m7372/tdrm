package com.alameere.drama;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Base {
    public static void start(Activity a, String title, JSONArray servers, JSONObject ctx) {
        Intent i = new Intent(a, PlayerActivity.class);
        i.putExtra("title", title); i.putExtra("servers", servers.toString());
        if (ctx != null) i.putExtra("ctx", ctx.toString());
        a.startActivity(i);
    }

    private static final int[] RESIZE = {AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_FILL, AspectRatioFrameLayout.RESIZE_MODE_ZOOM};
    private static final String[] RESIZE_NAMES = {"ملاءمة الشاشة", "تمديد كامل", "تكبير وقص"};
    private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};

    private ExoPlayer player;
    private PlayerView pv;
    private JSONArray servers;
    private int idx = 0, resizeIdx = 0;
    private float speed = 1f;
    private boolean started = false, autoChain = true;
    private long resumeAt = 0;
    private String title;
    private TextView qualityTv, statusTv, speedBtn;
    private LinearLayout topBar;
    private ImageView mark;
    private TextView titleTv;
    private JSONObject ctx;
    private FrameLayout root, panel;
    private LinearLayout panelSeasons, panelEps;
    // qualities of every server: resolved links + their master-playlist variants
    private final Map<Integer, Extractor.Resolved> resolved = new HashMap<>();
    private final Map<Integer, List<Extractor.Variant>> variants = new HashMap<>();
    private final Set<Integer> probing = new HashSet<>();
    private int pinH = 0, gen = 0;
    private String selectedVariantUrl = "";
    private TextView flashTv, nextBtn;
    private boolean resumeChecked = false;
    private float startBright, startVol;
    private int gesture = 0; // 1 brightness, 2 volume
    private AudioManager audio;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private WebView sniffer;
    private Runnable sniffTimeout;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        immersive();
        title = getIntent().getStringExtra("title");
        try { servers = new JSONArray(getIntent().getStringExtra("servers")); } catch (Exception e) { servers = new JSONArray(); }
        try { String c = getIntent().getStringExtra("ctx"); if (c != null) ctx = new JSONObject(c); } catch (Exception e) { ctx = null; }

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);

        pv = new PlayerView(this);
        pv.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        pv.setKeepContentOnPlayerReset(true);
        pv.setControllerShowTimeoutMs(3500);
        root.addView(pv, new FrameLayout.LayoutParams(-1, -1));

        // faded logo, bottom-right; hides while the video plays
        mark = new ImageView(this);
        mark.setImageResource(R.drawable.app_logo);
        mark.setAlpha(0.45f);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64), Gravity.BOTTOM | Gravity.RIGHT);
        ml.setMargins(0, 0, Ui.dp(this, 22), Ui.dp(this, 22));
        root.addView(mark, ml);

        statusTv = Ui.text(this, "", 14, Ui.WHITE, true);
        statusTv.setGravity(Gravity.CENTER);
        statusTv.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
        statusTv.setBackground(Ui.round(0xCC090B10, Ui.dp(this, 14), 0, 0));
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        sl.topMargin = Ui.dp(this, 90);
        root.addView(statusTv, sl);

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        topBar.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 26));
        topBar.setBackground(Ui.grad(0xE6000000, 0x00000000, GradientDrawable.Orientation.TOP_BOTTOM));
        root.addView(topBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        TextView back = barBtn("✕"); Ui.click(back, v -> finish()); topBar.addView(back);
        TextView t = Ui.text(this, title, 15, Ui.WHITE, true);
        titleTv = t;
        t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        topBar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        qualityTv = Ui.text(this, "—", 12, Ui.DARK, true);
        qualityTv.setPadding(Ui.dp(this, 9), Ui.dp(this, 3), Ui.dp(this, 9), Ui.dp(this, 3));
        qualityTv.setBackground(Ui.round(Ui.GOLD, Ui.dp(this, 8), 0, 0));
        topBar.addView(qualityTv);
        TextView q = barBtn("⚙ الجودة"); Ui.click(q, v -> qualityDialog()); topBar.addView(q);
        TextView r = barBtn("⤢ التمديد"); Ui.click(r, v -> cycleResize()); topBar.addView(r);
        speedBtn = barBtn("1x السرعة"); Ui.click(speedBtn, v -> speedDialog()); topBar.addView(speedBtn);
        TextView s = barBtn("☰ السيرفرات"); Ui.click(s, v -> serversDialog()); topBar.addView(s);
        if (ctx != null && ctx.optJSONArray("eps") != null && ctx.optJSONArray("eps").length() > 0) {
            TextView ep = barBtn("▤ الحلقات"); Ui.click(ep, v -> togglePanel()); topBar.addView(ep);
            nextBtn = barBtn("⏭ التالية"); Ui.click(nextBtn, v -> playNext()); topBar.addView(nextBtn);
        }

        pv.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) vis -> {
            topBar.setVisibility(vis);
            if (vis != View.VISIBLE) immersive();
        });

        // big centre hint for seek / brightness / volume
        flashTv = Ui.text(this, "", 22, Ui.WHITE, true);
        flashTv.setGravity(Gravity.CENTER);
        flashTv.setPadding(Ui.dp(this, 22), Ui.dp(this, 12), Ui.dp(this, 22), Ui.dp(this, 12));
        flashTv.setBackground(Ui.round(0xB3000000, Ui.dp(this, 18), 0, 0));
        flashTv.setAlpha(0f);
        root.addView(flashTv, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        pv.setControllerShowTimeoutMs(Ui.tv(this) ? 5000 : 3500);
        pv.setShowNextButton(false); pv.setShowPreviousButton(false);
        GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(@NonNull MotionEvent e) {
                gesture = 0;
                float b0 = getWindow().getAttributes().screenBrightness;
                startBright = b0 < 0 ? 0.5f : b0;
                startVol = audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                return true;
            }
            @Override public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                if (pv.isControllerFullyVisible()) pv.hideController(); else pv.showController();
                return true;
            }
            @Override public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (player == null) return false;
                seekBy(e.getX() > pv.getWidth() / 2f ? 10_000 : -10_000);
                return true;
            }
            @Override public boolean onScroll(MotionEvent e1, @NonNull MotionEvent e2, float dx, float dy) {
                if (e1 == null) return false;
                float tx = e2.getX() - e1.getX(), ty = e1.getY() - e2.getY();
                if (gesture == 0) {
                    if (Math.abs(ty) < Ui.dp(PlayerActivity.this, 18) || Math.abs(ty) < Math.abs(tx)) return false;
                    gesture = e1.getX() < pv.getWidth() / 2f ? 1 : 2;
                }
                float frac = ty / (pv.getHeight() * 0.8f);
                if (gesture == 1) {
                    float b = Math.max(0.02f, Math.min(1f, startBright + frac));
                    WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = b; getWindow().setAttributes(lp);
                    flash("☀ " + Math.round(b * 100) + "%");
                } else if (audio != null) {
                    int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    int v = Math.round(Math.max(0f, Math.min(1f, startVol + frac)) * max);
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
                    flash((v == 0 ? "🔇 " : "🔊 ") + Math.round(v * 100f / Math.max(1, max)) + "%");
                }
                return true;
            }
        });
        pv.setOnTouchListener((v, e) -> { gd.onTouchEvent(e); return true; });

        startServer(0);
    }

    private void flash(String s) {
        flashTv.setText(s);
        flashTv.animate().cancel();
        flashTv.setAlpha(1f);
        flashTv.animate().alpha(0f).setStartDelay(700).setDuration(300).start();
    }

    private void seekBy(long ms) {
        if (player == null) return;
        long d = player.getDuration();
        long t = Math.max(0, player.getCurrentPosition() + ms);
        if (d > 0) t = Math.min(t, d - 1000);
        player.seekTo(t);
        flash(ms > 0 ? "10+ ⏩" : "⏪ 10-");
    }

    private static int epNum(String n) {
        try { return Integer.parseInt(n.replaceAll("[^0-9]", "")); } catch (Exception e) { return -1; }
    }

    /** The episode after the one playing, by episode number. */
    private JSONObject nextEpisode() {
        if (ctx == null) return null;
        JSONArray eps = ctx.optJSONArray("eps");
        if (eps == null) return null;
        String cur = ctx.optString("cur");
        int curN = -1;
        for (int i = 0; i < eps.length(); i++) if (eps.optJSONObject(i).optString("id").equals(cur)) curN = epNum(eps.optJSONObject(i).optString("n"));
        if (curN < 0) return null;
        JSONObject best = null; int bestN = Integer.MAX_VALUE;
        for (int i = 0; i < eps.length(); i++) {
            int n = epNum(eps.optJSONObject(i).optString("n"));
            if (n > curN && n < bestN) { bestN = n; best = eps.optJSONObject(i); }
        }
        return best;
    }

    private void playNext() {
        JSONObject n = nextEpisode();
        if (n == null) { Toast.makeText(this, "هذه آخر حلقة متاحة", Toast.LENGTH_SHORT).show(); return; }
        savePos();
        switchEpisode(n.optString("id"), n.optString("n"));
    }

    // ---------- resume where you stopped ----------
    private SharedPreferences posPrefs() { return getSharedPreferences("positions", MODE_PRIVATE); }

    private void savePos() {
        if (player == null || !started || title == null) return;
        long d = player.getDuration(), p = player.getCurrentPosition();
        if (d <= 0) return;
        if (p > d - 90_000 || p < 30_000) posPrefs().edit().remove(title).apply();
        else posPrefs().edit().putLong(title, p).apply();
    }

    private static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---------- remote control ----------
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (panel != null && panel.getVisibility() == View.VISIBLE) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_MENU) { if (down) qualityDialog(); return true; }
        if (player != null && !pv.isControllerFullyVisible()) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (down) { if (player.isPlaying()) player.pause(); else player.play(); pv.showController(); }
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (down) seekBy(-10_000); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) seekBy(10_000); return true;
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) pv.showController(); return true;
                default: break;
            }
        } else if (player != null && down) {
            if (k == KeyEvent.KEYCODE_BACK && e.getRepeatCount() == 0) { pv.hideController(); return true; }
            pv.showController(); // keep controls up while moving around them
        }
        return super.dispatchKeyEvent(e);
    }

    private TextView barBtn(String s) {
        TextView b = Ui.text(this, s, 13, Ui.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        b.setBackground(Ui.round(0x33FFFFFF, Ui.dp(this, 18), 0x44FFFFFF, Ui.dp(this, 1)));
        Ui.fg(b, Ui.ripple(Ui.dp(this, 18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(Ui.dp(this, 6));
        b.setLayoutParams(lp);
        return b;
    }

    private void immersive() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.hide(WindowInsetsCompat.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    private void status(String s) {
        statusTv.setText(s);
        statusTv.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private String serverName(int i) {
        JSONObject s = servers.optJSONObject(i);
        return s == null ? "" : s.optString("name", "سيرفر " + (i + 1));
    }

    private void startServer(int i) {
        if (i >= servers.length()) { allFailed(); return; }
        idx = i;
        started = false;
        stopSniffer();
        selectedVariantUrl = "";
        Extractor.Resolved cached = resolved.get(i);
        if (cached != null) { play(cached); return; }
        JSONObject s = servers.optJSONObject(i);
        status("جاري تجهيز " + serverName(i) + " (" + (i + 1) + "/" + servers.length() + ")...");
        final String url = s.optString("url"), ua = s.optString("ua"), referer = s.optString("referer");
        final int g = gen;
        probing.add(i);
        Api.IO.execute(() -> {
            Extractor.Resolved r = null;
            try { r = Extractor.resolve(url, ua); } catch (Exception ignored) {}
            if (r != null && !referer.isEmpty() && (r.referer == null || r.referer.isEmpty()))
                r = new Extractor.Resolved(r.url, r.ua, referer);
            final Extractor.Resolved fr = r;
            final List<Extractor.Variant> vs = fr == null ? null : Extractor.variants(fr);
            runOnUiThread(() -> {
                if (isFinishing() || g != gen) return;
                probing.remove(i);
                if (fr != null) { resolved.put(i, fr); variants.put(i, vs); }
                if (idx != i) return;
                if (fr == null) sniff(i, url, g);
                else play(fr);
            });
        });
    }

    /**
     * Last resort extraction: load the embed page in a hidden WebView and
     * capture the stream URL its own player requests, then play that link
     * in the internal player. The WebView never shows video itself.
     */
    private void sniff(int i, String url, int g) {
        if (isFinishing() || g != gen || idx != i) return;
        status("جاري سحب البث من " + serverName(i) + "...");
        stopSniffer();
        final boolean[] done = {false};
        WebView w = new WebView(this);
        sniffer = w;
        w.setAlpha(0f);
        root.addView(w, new FrameLayout.LayoutParams(-1, -1));
        WebSettings ws = w.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUserAgentString(Api.BROWSER_UA);
        ws.setLoadsImagesAutomatically(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        String referer = servers.optJSONObject(i) == null ? "" : servers.optJSONObject(i).optString("referer");
        w.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String u = req.getUrl() == null ? "" : req.getUrl().toString();
                String low = u.toLowerCase(Locale.US);
                if (!done[0] && (low.contains(".m3u8") || low.contains(".mp4") || low.contains("/master") || low.contains("playlist"))
                        && !low.contains("thumb") && !low.contains("preview") && !low.contains(".jpg") && !low.contains(".png") && !low.contains(".css") && !low.contains(".js")) {
                    done[0] = true;
                    String ref = req.getRequestHeaders() == null ? null : req.getRequestHeaders().get("Referer");
                    if (ref == null || ref.isEmpty()) {
                        try { URI uri = new URI(url); ref = uri.getScheme() + "://" + uri.getHost() + "/"; } catch (Exception ignored) {}
                    }
                    String ua = req.getRequestHeaders() == null ? null : req.getRequestHeaders().get("User-Agent");
                    Extractor.Resolved r = new Extractor.Resolved(u, ua == null || ua.isEmpty() ? Api.BROWSER_UA : ua, ref);
                    ui.post(() -> {
                        if (isFinishing() || g != gen || idx != i) return;
                        stopSniffer();
                        resolved.put(i, r);
                        Api.IO.execute(() -> {
                            List<Extractor.Variant> vs = Extractor.variants(r);
                            ui.post(() -> { if (g == gen) variants.put(i, vs); });
                        });
                        play(r);
                    });
                }
                return super.shouldInterceptRequest(view, req);
            }
            @Override public void onPageFinished(WebView view, String pageUrl) {
                nudge(view, done, i, url, g);
            }
        });
        Map<String, String> headers = new HashMap<>();
        if (!referer.isEmpty()) headers.put("Referer", referer);
        w.loadUrl(url, headers);
        sniffTimeout = () -> {
            if (done[0] || isFinishing() || g != gen || idx != i) return;
            done[0] = true;
            stopSniffer();
            if (autoChain && i + 1 < servers.length()) startServer(i + 1);
            else if (autoChain) allFailed();
            else { status("تعذر استخراج البث من " + serverName(i) + "\nاختر سيرفراً آخر من ☰ السيرفرات"); pv.showController(); }
        };
        ui.postDelayed(sniffTimeout, 40000);
    }

    private void nudge(WebView view, boolean[] done, int i, String url, int g) {
        if (done[0] || isFinishing() || g != gen || idx != i || sniffer != view) return;
        view.evaluateJavascript(
                "(function(){try{document.querySelectorAll('video').forEach(function(v){v.muted=true;var p=v.play&&v.play();p&&p.catch&&p.catch(function(){});});}catch(e){}"
                + "try{var b=document.querySelector('.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,button[class*=play],[id*=play]');b&&b.click();}catch(e){}"
                + "try{if(window.jwplayer){var p=jwplayer();p&&p.play&&p.play();}}catch(e){}"
                + "try{var v=document.querySelector('video');if(v&&(v.currentSrc||v.src))return v.currentSrc||v.src;}catch(e){}"
                + "try{if(window.jwplayer){var pl=jwplayer().getPlaylist&&jwplayer().getPlaylist();if(pl&&pl[0]&&pl[0].sources&&pl[0].sources[0])return pl[0].sources[0].file;}}catch(e){}"
                + "return '';})()",
                value -> {
                    if (done[0] || value == null) return;
                    String u = value.replace("\\/", "/").replaceAll("^\"|\"$", "");
                    String low = u.toLowerCase(Locale.US);
                    if ((low.contains(".m3u8") || low.contains(".mp4")) && low.startsWith("http")) {
                        done[0] = true;
                        String ref;
                        try { URI uri = new URI(url); ref = uri.getScheme() + "://" + uri.getHost() + "/"; } catch (Exception e) { ref = null; }
                        Extractor.Resolved r = new Extractor.Resolved(u, Api.BROWSER_UA, ref);
                        if (isFinishing() || g != gen || idx != i) return;
                        stopSniffer();
                        resolved.put(i, r);
                        play(r);
                    }
                });
        ui.postDelayed(() -> nudge(view, done, i, url, g), 3000);
    }

    private void stopSniffer() {
        if (sniffTimeout != null) { ui.removeCallbacks(sniffTimeout); sniffTimeout = null; }
        if (sniffer != null) {
            try { sniffer.stopLoading(); root.removeView(sniffer); sniffer.destroy(); } catch (Exception ignored) {}
            sniffer = null;
        }
    }

    private static boolean webOnly(String u) {
        String l = u.toLowerCase(Locale.US);
        return l.contains("mail.ru");
    }

    /** Once playback starts, look up the qualities of the other servers in the background. */
    private void probeOthers() {
        final int g = gen;
        for (int k = 0; k < Math.min(servers.length(), 12); k++) {
            final int i = k;
            if (resolved.containsKey(i) || probing.contains(i) || variants.containsKey(i)) continue;
            JSONObject s = servers.optJSONObject(i);
            final String url = s.optString("url"), ua = s.optString("ua"), referer = s.optString("referer");
            if (webOnly(url)) continue;
            probing.add(i);
            Api.IO.execute(() -> {
                Extractor.Resolved r = null;
                try { r = Extractor.resolve(url, ua); } catch (Exception ignored) {}
                if (r != null && !referer.isEmpty() && (r.referer == null || r.referer.isEmpty()))
                    r = new Extractor.Resolved(r.url, r.ua, referer);
                final Extractor.Resolved fr = r;
                final List<Extractor.Variant> vs = fr == null ? new ArrayList<>() : Extractor.variants(fr);
                runOnUiThread(() -> {
                    if (g != gen) return;
                    probing.remove(i);
                    if (fr != null) resolved.put(i, fr);
                    variants.put(i, vs);
                });
            });
        }
    }

    private void play(Extractor.Resolved r) {
        if (player != null) { player.release(); player = null; }
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(r.ua == null || r.ua.isEmpty() ? Api.BROWSER_UA : r.ua)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000).setReadTimeoutMs(25000);
        if (r.referer != null) {
            Map<String, String> h = new HashMap<>();
            h.put("Referer", r.referer);
            try { URI u = new URI(r.referer); h.put("Origin", u.getScheme() + "://" + u.getHost()); } catch (Exception ignored) {}
            http.setDefaultRequestProperties(h);
        }
        player = new ExoPlayer.Builder(this)
                .setBandwidthMeter(new DefaultBandwidthMeter.Builder(this).setInitialBitrateEstimate(Ui.lowRam(this) ? 1_500_000L : 4_000_000L).build())
                .setLoadControl(Ui.lowRam(this)
                        ? new androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 30_000, 1_500, 3_000).build()
                        : new androidx.media3.exoplayer.DefaultLoadControl.Builder().build())
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
        applyPin();
        pv.setPlayer(player);
        pv.setResizeMode(RESIZE[resizeIdx]);
        MediaItem.Builder mb = new MediaItem.Builder().setUri(r.url);
        String low = r.url.toLowerCase(Locale.US);
        if (low.contains(".m3u8")) mb.setMimeType(MimeTypes.APPLICATION_M3U8);
        else if (low.contains(".mpd")) mb.setMimeType(MimeTypes.APPLICATION_MPD);
        player.setMediaItem(mb.build());
        player.setPlaybackSpeed(speed);
        player.addListener(new Player.Listener() {
            @Override public void onIsPlayingChanged(boolean playing) {
                mark.animate().alpha(playing ? 0f : 0.45f).setDuration(playing ? 900 : 400).start();
                if (playing) { if (!started) probeOthers(); started = true; status(""); }
            }
            @Override public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_BUFFERING && !started) status("جاري التحميل من " + serverName(idx) + "...");
                if (st == Player.STATE_READY) { status(""); updateQuality(); }
                if (st == Player.STATE_ENDED) {
                    if (title != null) posPrefs().edit().remove(title).apply();
                    JSONObject n = nextEpisode();
                    if (n != null) {
                        status("الحلقة التالية (" + n.optString("n") + ") خلال 5 ثوانٍ...");
                        ui.postDelayed(() -> { if (!isFinishing() && player != null && player.getPlaybackState() == Player.STATE_ENDED) switchEpisode(n.optString("id"), n.optString("n")); }, 5000);
                    }
                }
            }
            @Override public void onVideoSizeChanged(@NonNull VideoSize vs) { updateQuality(); }
            @Override public void onTracksChanged(@NonNull Tracks tracks) { updateQuality(); }
            @Override public void onPlayerError(@NonNull PlaybackException e) {
                if (!started && autoChain && idx + 1 < servers.length()) {
                    Toast.makeText(PlayerActivity.this, serverName(idx) + " لا يعمل، تجربة التالي...", Toast.LENGTH_SHORT).show();
                    startServer(idx + 1);
                } else {
                    status("خطأ في التشغيل (" + e.getErrorCodeName() + ")\nجرّب سيرفراً آخر من ☰ السيرفرات");
                    pv.showController();
                }
            }
        });
        player.prepare();
        if (resumeAt == 0 && !resumeChecked) {
            resumeChecked = true;
            long saved = title == null ? 0 : posPrefs().getLong(title, 0);
            if (saved > 0) { resumeAt = saved; Toast.makeText(this, "متابعة من " + clock(saved), Toast.LENGTH_SHORT).show(); }
        }
        if (resumeAt > 0) { player.seekTo(resumeAt); resumeAt = 0; }
        player.setPlayWhenReady(true);
    }

    private void updateQuality() {
        if (player == null) return;
        Format f = player.getVideoFormat();
        int h = f != null ? f.height : player.getVideoSize().height;
        if (h <= 0) { qualityTv.setText("—"); return; }
        String label = h >= 2100 ? "4K" : h >= 1400 ? "1440p" : h + "p";
        if (f != null && f.bitrate > 0) label += String.format(Locale.US, " • %.1fMbps", f.bitrate / 1_000_000f);
        qualityTv.setText(label);
    }

    private static String qLabel(int h) {
        return h >= 2100 ? "4K" : h >= 1400 ? "1440p" : h >= 1000 ? "1080p FHD" : h >= 700 ? "720p HD" : h + "p";
    }

    /** Heights a server offers: its master playlist, plus what the player itself sees for the current one. */
    private List<Integer> heights(int s) {
        List<Integer> hs = new ArrayList<>();
        List<Extractor.Variant> vs = variants.get(s);
        if (vs != null) for (Extractor.Variant v : vs) if (v.h > 0 && !hs.contains(v.h)) hs.add(v.h);
        JSONObject server = servers.optJSONObject(s);
        if (server != null) {
            int named = Extractor.heightOf(server.optString("name"));
            if (named <= 0) named = Extractor.heightOf(server.optString("url"));
            if (named > 0 && !hs.contains(named)) hs.add(named);
        }
        if (s == idx && player != null) {
            for (Tracks.Group g : player.getCurrentTracks().getGroups()) {
                if (g.getType() != C.TRACK_TYPE_VIDEO) continue;
                for (int i = 0; i < g.length; i++) {
                    int h = g.getTrackFormat(i).height;
                    if (h > 0 && !hs.contains(h)) hs.add(h);
                }
            }
            if (hs.isEmpty()) { int h = player.getVideoSize().height; if (h > 0) hs.add(h); }
        }
        Collections.sort(hs, (x, y) -> y - x);
        return hs;
    }

    private void applyPin() {
        if (player == null) return;
        androidx.media3.common.TrackSelectionParameters.Builder pb = player.getTrackSelectionParameters().buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO);
        if (pinH > 0 && selectedVariantUrl.isEmpty()) pb.setMaxVideoSize(Integer.MAX_VALUE, pinH).setMinVideoSize(0, pinH);
        else pb.clearVideoSizeConstraints().setMinVideoSize(0, 0);
        player.setTrackSelectionParameters(pb.build());
    }

    private void startVariant(int server, Extractor.Variant v) {
        if (player != null && started) resumeAt = player.getCurrentPosition();
        autoChain = false;
        pinH = v.h;
        selectedVariantUrl = v.url;
        idx = server;
        started = false;
        Extractor.Resolved base = resolved.get(server);
        JSONObject s = servers.optJSONObject(server);
        String ua = base != null ? base.ua : (s == null ? "" : s.optString("ua"));
        String referer = base != null ? base.referer : (s == null ? "" : s.optString("referer"));
        play(new Extractor.Resolved(v.url, ua, referer));
    }

    private void qualityDialog() {
        if (player == null) { Toast.makeText(this, "انتظر بدء التشغيل", Toast.LENGTH_SHORT).show(); return; }
        if (started) probeOthers();
        // One entry per quality across every server: several hosters carry
        // the same episode at 720p, 480p... and each is its own server, so
        // the current server alone often looks single-quality. Choosing a
        // quality plays it from the best server that offers it.
        Map<Integer, Extractor.Variant> variantByHeight = new HashMap<>();
        Map<Integer, Integer> serverByHeight = new HashMap<>();
        List<Integer> order = new ArrayList<>();
        order.add(idx);
        for (int i = 0; i < servers.length(); i++) if (i != idx) order.add(i);
        for (int s : order) {
            List<Extractor.Variant> vs = variants.get(s);
            if (vs != null) for (Extractor.Variant v : vs) {
                if (v.h <= 0) continue;
                if (!serverByHeight.containsKey(v.h)) {
                    serverByHeight.put(v.h, s);
                    variantByHeight.put(v.h, v);
                }
            }
            for (int h : heights(s)) if (!serverByHeight.containsKey(h)) serverByHeight.put(h, s);
        }
        List<Integer> hs = new ArrayList<>(serverByHeight.keySet());
        Collections.sort(hs, (a, b) -> b - a);
        int pending = 0;
        for (int i = 0; i < servers.length(); i++) if (probing.contains(i)) pending++;
        if (hs.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("الجودة")
                    .setMessage(pending > 0 ? "جاري فحص الجودات..." : "هذا المصدر يوفر جودة واحدة فقط.")
                    .setPositiveButton("حسناً", null).show();
            return;
        }
        final List<String> names = new ArrayList<>();
        names.add("تلقائي (حسب سرعة الإنترنت)");
        int checked = pinH == 0 && selectedVariantUrl.isEmpty() ? 0 : -1;
        for (int h : hs) {
            if (h == pinH) checked = names.size();
            names.add(qLabel(h));
        }
        String t = "الجودة" + (pending > 0 ? "  (جاري فحص " + pending + "...)" : "");
        new AlertDialog.Builder(this).setTitle(t)
                .setSingleChoiceItems(names.toArray(new String[0]), checked, (d, w) -> {
                    d.dismiss();
                    if (w == 0) {
                        pinH = 0;
                        if (!selectedVariantUrl.isEmpty()) {
                            if (player != null && started) resumeAt = player.getCurrentPosition();
                            startServer(idx);
                        } else applyPin();
                        return;
                    }
                    int h = hs.get(w - 1);
                    int s = serverByHeight.get(h);
                    Extractor.Variant v = variantByHeight.get(h);
                    if (player != null && started) resumeAt = player.getCurrentPosition();
                    if (v != null) { startVariant(s, v); return; }
                    pinH = h;
                    if (s == idx && selectedVariantUrl.isEmpty()) { applyPin(); return; }
                    autoChain = false;
                    startServer(s);
                }).show();
    }

    private void cycleResize() {
        resizeIdx = (resizeIdx + 1) % RESIZE.length;
        pv.setResizeMode(RESIZE[resizeIdx]);
        Toast.makeText(this, RESIZE_NAMES[resizeIdx], Toast.LENGTH_SHORT).show();
    }

    private void speedDialog() {
        String[] n = new String[SPEEDS.length]; int checked = 2;
        for (int i = 0; i < SPEEDS.length; i++) {
            n[i] = (SPEEDS[i] == 1f ? "عادي " : "") + trim(SPEEDS[i]) + "x";
            if (SPEEDS[i] == speed) checked = i;
        }
        new AlertDialog.Builder(this).setTitle("سرعة التشغيل").setSingleChoiceItems(n, checked, (d, w) -> {
            speed = SPEEDS[w];
            if (player != null) player.setPlaybackSpeed(speed);
            speedBtn.setText(trim(speed) + "x السرعة");
            d.dismiss();
        }).show();
    }

    private static String trim(float f) { return f == (int) f ? String.valueOf((int) f) : String.valueOf(f); }

    private void serversDialog() {
        String[] n = new String[servers.length()];
        for (int i = 0; i < n.length; i++) n[i] = serverName(i);
        new AlertDialog.Builder(this).setTitle("السيرفرات").setSingleChoiceItems(n, idx, (d, w) -> {
            d.dismiss();
            if (player != null && started) resumeAt = player.getCurrentPosition();
            autoChain = false;
            pinH = 0;
            startServer(w);
        }).show();
    }

    private void allFailed() {
        status("");
        new AlertDialog.Builder(this).setTitle("تعذر التشغيل")
                .setMessage("لم أستطع استخراج رابط بث مباشر من السيرفرات. جرّب سيرفراً آخر أو أعد المحاولة.")
                .setPositiveButton("السيرفرات", (d, w) -> serversDialog())
                .setNeutralButton("إعادة المحاولة", (d, w) -> { autoChain = true; resolved.clear(); variants.clear(); startServer(0); })
                .setNegativeButton("رجوع", (d, w) -> finish())
                .setCancelable(false).show();
    }

    // ---------- seasons & episodes side panel ----------
    private void togglePanel() {
        if (panel != null && panel.getVisibility() == View.VISIBLE) { closePanel(); return; }
        if (panel == null) buildPanel();
        renderPanel();
        pv.hideController();
        panel.setVisibility(View.VISIBLE);
        panel.setTranslationX(Ui.dp(this, 340));
        panel.animate().translationX(0).setDuration(220).start();
        if (panelEps.getChildCount() > 0) panelEps.post(() -> panelEps.getChildAt(0).requestFocus());
    }

    private void closePanel() {
        if (panel == null) return;
        panel.animate().translationX(Ui.dp(this, 340)).setDuration(200).withEndAction(() -> panel.setVisibility(View.GONE)).start();
    }

    private void buildPanel() {
        panel = new FrameLayout(this);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setBackground(Ui.grad(0xF7090B10, 0xE6121620, GradientDrawable.Orientation.LEFT_RIGHT));
        panel.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 10));
        panel.addView(col, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = Ui.text(this, ctx.optString("series", "الحلقات"), 16, Ui.WHITE, true);
        h.setSingleLine(true); h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = barBtn("✕"); Ui.click(x, v -> closePanel()); head.addView(x);
        col.addView(head);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        panelSeasons = new LinearLayout(this);
        panelSeasons.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        hs.addView(panelSeasons);
        col.addView(hs);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        panelEps = new LinearLayout(this); panelEps.setOrientation(LinearLayout.VERTICAL);
        panelEps.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 20));
        sv.addView(panelEps);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(panel, new FrameLayout.LayoutParams(Ui.dp(this, 340), -1, Gravity.RIGHT));
        panel.setVisibility(View.GONE);
    }

    private void renderPanel() {
        panelSeasons.removeAllViews();
        JSONArray seasons = ctx.optJSONArray("seasons");
        int cur = ctx.optInt("season", 0);
        if (seasons != null && seasons.length() > 1) for (int i = 0; i < seasons.length(); i++) {
            JSONObject sn = seasons.optJSONObject(i);
            TextView c = Ui.pill(this, sn.optString("name"), i == cur);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(Ui.dp(this, 6));
            final int si = i;
            Ui.click(c, v -> loadSeason(si));
            panelSeasons.addView(c, lp);
        }
        panelEps.removeAllViews();
        JSONArray eps = ctx.optJSONArray("eps");
        String curId = ctx.optString("cur");
        LinearLayout row = null;
        int per = 4;
        for (int i = 0; eps != null && i < eps.length(); i++) {
            if (i % per == 0) { row = new LinearLayout(this); panelEps.addView(row); }
            JSONObject e = eps.optJSONObject(i);
            boolean playing = e.optString("id").equals(curId);
            TextView t = Ui.text(this, (playing ? "▶ " : "") + e.optString("n"), 14, playing ? Ui.DARK : Ui.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(playing ? Ui.round(Ui.GOLD, Ui.dp(this, 12), 0, 0) : Ui.round(0x22FFFFFF, Ui.dp(this, 12), 0x33FFFFFF, Ui.dp(this, 1)));
            Ui.fg(t, Ui.ripple(Ui.dp(this, 12)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1);
            lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
            Ui.click(t, v -> { closePanel(); switchEpisode(e.optString("id"), e.optString("n")); });
            row.addView(t, lp);
        }
        int rest = eps == null ? 0 : eps.length() % per;
        if (rest != 0 && row != null) for (int k = rest; k < per; k++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
    }

    private void loadSeason(int si) {
        JSONArray seasons = ctx.optJSONArray("seasons");
        if (seasons == null) return;
        String slug = seasons.optJSONObject(si).optString("slug");
        panelEps.removeAllViews();
        panelEps.addView(Ui.text(this, "جاري تحميل الحلقات...", 13, Ui.MUTED, false));
        Api.IO.execute(() -> {
            try {
                JSONArray eps = Nav.movSeasonEpisodes(slug, false);
                runOnUiThread(() -> {
                    try { ctx.put("season", si); ctx.put("eps", eps); } catch (Exception ignored) {}
                    renderPanel();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { panelEps.removeAllViews(); panelEps.addView(Ui.text(this, "تعذر تحميل الحلقات", 13, Ui.MUTED, false)); });
            }
        });
    }

    private void switchEpisode(String id, String n) {
        savePos();
        if (player != null) player.stop();
        status("جاري تجهيز الحلقة " + n + "...");
        final boolean kr = "kr".equals(ctx.optString("src"));
        String seasonName = "";
        JSONArray seasons = ctx.optJSONArray("seasons");
        if (!kr && seasons != null && seasons.optJSONObject(ctx.optInt("season")) != null) seasonName = " • " + seasons.optJSONObject(ctx.optInt("season")).optString("name");
        final String newTitle = ctx.optString("series") + seasonName + " • الحلقة " + n;
        String slug = "";
        JSONArray eps = ctx.optJSONArray("eps");
        if (eps != null) for (int i = 0; i < eps.length(); i++) {
            JSONObject e = eps.optJSONObject(i);
            if (e != null && id.equals(e.optString("id"))) { slug = e.optString("slug"); break; }
        }
        final String epSlug = slug;
        Api.IO.execute(() -> {
            try {
                JSONArray s = kr ? Nav.krServers(id) : Nav.movServers(id, epSlug);
                runOnUiThread(() -> {
                    if (s.length() == 0) { status("لا توجد سيرفرات لهذه الحلقة"); return; }
                    servers = s; title = newTitle; titleTv.setText(newTitle);
                    try { ctx.put("cur", id); } catch (Exception ignored) {}
                    autoChain = true; resumeAt = 0; resumeChecked = false;
                    gen++; resolved.clear(); variants.clear(); probing.clear();
                    startServer(0);
                });
            } catch (Exception e) { runOnUiThread(() -> status("تعذر جلب سيرفرات الحلقة: " + e.getMessage())); }
        });
    }

    @Override public void onBackPressed() {
        if (panel != null && panel.getVisibility() == View.VISIBLE) { closePanel(); return; }
        super.onBackPressed();
    }

    @Override protected void onResume() { super.onResume(); immersive(); }
    @Override protected void onPause() { super.onPause(); savePos(); if (player != null) player.pause(); }
    @Override protected void onDestroy() { super.onDestroy(); if (player != null) { player.release(); player = null; } }
}
