package com.alameere.drama;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Network + one-week disk cache for API responses. */
public final class Api {
    public static final String KR = "https://api.dfkz.site/krmzi/";
    public static final String MOV = "https://wecima.bar/api.php";
    public static final long WEEK = 7L * 24 * 3600 * 1000;
    public static final String BROWSER_UA = "Mozilla/5.0 (Linux; Android 13; SM-S901B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    public static final ExecutorService IO = Executors.newFixedThreadPool(6);
    private static File dir;

    public static void init(Context c) {
        dir = new File(c.getCacheDir(), "api");
        dir.mkdirs();
        IO.execute(() -> {
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) if (System.currentTimeMillis() - f.lastModified() > WEEK) f.delete();
        });
    }

    public static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    /** Cached GET: served from disk for a week unless force=true. Falls back to cache when offline. */
    public static String get(String url, boolean force) throws IOException {
        File f = new File(dir, md5(url));
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < WEEK) return read(f);
        try {
            String body = fetch(url, null);
            String t = body.trim();
            if (t.startsWith("{") || t.startsWith("[")) {
                try (OutputStream o = new FileOutputStream(f)) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            return body;
        } catch (IOException e) {
            if (f.exists()) return read(f);
            throw e;
        }
    }

    public static Object json(String body) throws Exception {
        return new JSONTokener(body).nextValue();
    }

    public static JSONObject obj(String body) throws Exception {
        Object o = json(body);
        if (o instanceof JSONObject) return (JSONObject) o;
        if (o instanceof JSONArray) return new JSONObject().put("data", o);
        throw new IOException("استجابة غير مفهومة من الخادم");
    }

    public static String fetch(String url, Map<String, String> headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        if (url.contains("wecima.bar")) {
            c.setRequestProperty("User-Agent", "okhttp/4.12.0");
            c.setRequestProperty("X-App-Key", "sv_x9k2m7p4q8n3r6t1w5y0z");
            c.setRequestProperty("X-App-Sig", "0de08ec6cd0526dcc699041ed8e6dfb3");
            c.setRequestProperty("X-App-Chk", "cebe2159");
            c.setRequestProperty("X-Device-ID", "3b29c9ef4e872d8a");
            c.setRequestProperty("X-Device-Name", "Samsung SM-S901B");
        } else {
            c.setRequestProperty("User-Agent", BROWSER_UA);
        }
        c.setRequestProperty("Accept", "application/json, text/html, */*");
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        if (in == null) throw new IOException("HTTP " + code);
        String body = readStream(in);
        if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
        return body;
    }

    private static String read(File f) throws IOException { return readStream(new FileInputStream(f)); }

    private static String readStream(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    private static String md5(String s) {
        try {
            byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) { return String.valueOf(s.hashCode()); }
    }
}
