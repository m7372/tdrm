package com.alameere.drama;

import android.annotation.SuppressLint;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** Fallback for servers whose direct link can't be extracted: plays the embed page full screen. */
public class WebPlayerActivity extends AppCompatActivity {
    private WebView web;
    private FrameLayout root;
    private View custom;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.hide(WindowInsetsCompat.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);
        String url = getIntent().getStringExtra("url");
        final String host = Uri.parse(url).getHost();

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setUserAgentString(Api.BROWSER_UA);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String h = r.getUrl().getHost();
                return h == null || host == null || !h.endsWith(host); // block ad redirects
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                custom = view; root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }
            @Override public void onHideCustomView() {
                if (custom != null) { root.removeView(custom); custom = null; }
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.app_logo);
        mark.setAlpha(0.45f);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.RIGHT);
        ml.setMargins(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        root.addView(mark, ml);
        mark.animate().alpha(0f).setStartDelay(6000).setDuration(900).start();

        web.loadUrl(url);
    }

    @Override public void onBackPressed() {
        if (custom != null) { web.getWebChromeClient(); root.removeView(custom); custom = null; return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() { if (web != null) { web.destroy(); } super.onDestroy(); }
}
