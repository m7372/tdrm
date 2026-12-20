package com.alameere.drama;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks GitHub Releases for a newer APK, downloads it and opens the system installer. */
public class Updater {
    private static final String LATEST = "https://api.github.com/repos/m7372/tdrm/releases/latest";
    private final Activity a;
    private File pendingApk;

    public Updater(Activity a) { this.a = a; }

    private int currentVersion() {
        try {
            PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return 0; }
    }

    private static String read(HttpURLConnection c) throws IOException {
        InputStream in = c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    /** @param manual true when the user pressed the button (shows "up to date" / errors). */
    public void check(boolean manual) {
        if (manual) toast("جاري البحث عن تحديث...");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(LATEST).openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(20000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "AlameereDrama-Updater");
                if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                JSONObject rel = new JSONObject(read(c));
                String tag = rel.optString("tag_name", "");
                int remote = 0;
                try { remote = Integer.parseInt(tag.replaceAll("[^0-9]", "")); } catch (Exception ignored) {}
                String apkUrl = null;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) for (int i = 0; i < assets.length(); i++) {
                    JSONObject as = assets.optJSONObject(i);
                    if (as != null && as.optString("name").endsWith(".apk")) { apkUrl = as.optString("browser_download_url"); break; }
                }
                int local = currentVersion();
                final int fr = remote; final String fu = apkUrl; final String notes = rel.optString("body", "");
                a.runOnUiThread(() -> {
                    if (a.isFinishing()) return;
                    if (fu != null && fr > local) {
                        new AlertDialog.Builder(a)
                            .setTitle("تحديث جديد متوفر")
                            .setMessage("الإصدار " + fr + " متوفر (الحالي " + local + ")." + (notes.isEmpty() ? "" : "\n\n" + notes))
                            .setPositiveButton("تحديث الآن", (d, w) -> download(fu, fr))
                            .setNegativeButton("لاحقاً", null)
                            .show();
                    } else if (manual) toast("أنت على آخر إصدار (" + local + ")");
                });
            } catch (Exception e) {
                if (manual) a.runOnUiThread(() -> toast("تعذر التحقق من التحديث: " + e.getMessage()));
            }
        }).start();
    }

    @SuppressWarnings("deprecation")
    private void download(String url, int version) {
        ProgressDialog pd = new ProgressDialog(a);
        pd.setTitle("تنزيل التحديث");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100); pd.setCancelable(false); pd.show();
        new Thread(() -> {
            try {
                File dir = new File(a.getExternalFilesDir(null), "updates");
                dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();
                File apk = new File(dir, "AlameereDrama-" + version + ".apk");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setInstanceFollowRedirects(true);
                c.setConnectTimeout(15000); c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent", "AlameereDrama-Updater");
                int code = c.getResponseCode();
                if (code / 100 == 3) { // cross-host redirect
                    c = (HttpURLConnection) new URL(c.getHeaderField("Location")).openConnection();
                    code = c.getResponseCode();
                }
                if (code != 200) throw new IOException("HTTP " + code);
                int total = c.getContentLength();
                InputStream in = c.getInputStream();
                OutputStream out = new FileOutputStream(apk);
                byte[] buf = new byte[16384]; int n; long got = 0;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n); got += n;
                    if (total > 0) { final int pct = (int) (got * 100 / total); a.runOnUiThread(() -> pd.setProgress(pct)); }
                }
                out.close(); in.close();
                a.runOnUiThread(() -> { pd.dismiss(); install(apk); });
            } catch (Exception e) {
                a.runOnUiThread(() -> { pd.dismiss(); toast("فشل تنزيل التحديث: " + e.getMessage()); });
            }
        }).start();
    }

    private void install(File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            pendingApk = apk;
            new AlertDialog.Builder(a)
                .setTitle("السماح بالتثبيت")
                .setMessage("فعّل \"السماح من هذا المصدر\" ثم ارجع للتطبيق لإكمال التحديث.")
                .setPositiveButton("فتح الإعدادات", (d, w) -> a.startActivity(new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()))))
                .setNegativeButton("إلغاء", null)
                .show();
            return;
        }
        // Android 5/6 installers cannot read content:// links; give them the file directly.
        Uri uri = Build.VERSION.SDK_INT >= 24 ? FileProvider.getUriForFile(a, a.getPackageName() + ".updates", apk) : Uri.fromFile(apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }

    /** Call from onResume: continues the install after the user allowed unknown sources. */
    public void resume() {
        if (pendingApk != null && (Build.VERSION.SDK_INT < 26 || a.getPackageManager().canRequestPackageInstalls())) {
            File f = pendingApk; pendingApk = null; install(f);
        }
    }

    private void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); }
}
