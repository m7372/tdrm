package com.alameere.drama;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Nav {
    public static void open(Activity a, Item it) {
        if (Item.KR_EPISODE.equals(it.type)) {
            playKr(a, it.id, Item.clean(it.title) + (it.badge.isEmpty() ? "" : " • " + it.badge), null);
            return;
        }
        Intent i = new Intent(a, DetailsActivity.class);
        it.put(i);
        a.startActivity(i);
    }

    public static void list(Activity a, String title, String kind, String arg) {
        Intent i = new Intent(a, ListActivity.class);
        i.putExtra("title", title); i.putExtra("kind", kind); i.putExtra("arg", arg);
        a.startActivity(i);
    }

    private static int rank(String url) {
        String u = url.toLowerCase();
        if (u.contains("arabhd") || u.contains("arabveturk") || u.contains("iplayerhls") || u.contains("artrk")) return 0;
        if (u.contains("anaplayer") || u.contains("cdnplus")) return 1;
        if (u.contains("ok.ru") || u.contains("mail.ru")) return 3;
        return 2;
    }

    /** Turkish episode servers, best extractable first. */
    public static JSONArray krServers(String epId) throws Exception {
        JSONObject j = Api.obj(Api.get(Api.KR + "ep.php?epid=" + Api.enc(epId), false));
        JSONArray s = j.optJSONArray("servers");
        List<JSONObject> list = new ArrayList<>();
        if (s != null) for (int i = 0; i < s.length(); i++) {
            JSONObject x = s.optJSONObject(i); if (x == null) continue;
            String u = x.optString("embed_url", x.optString("url"));
            if (u.startsWith("//")) u = "https:" + u;
            if (u.isEmpty()) continue;
            list.add(new JSONObject().put("name", x.optString("name", "سيرفر " + (i + 1))).put("url", u));
        }
        Collections.sort(list, (p, q) -> rank(p.optString("url")) - rank(q.optString("url")));
        JSONArray out = new JSONArray(); for (JSONObject o : list) out.put(o);
        return out;
    }

    private static void addMovServer(JSONArray out, String name, String url, String ua, String referer) throws Exception {
        if (url == null) return;
        url = url.trim();
        if (url.startsWith("//")) url = "https:" + url;
        if (url.isEmpty()) return;
        for (int i = 0; i < out.length(); i++) if (url.equals(out.optJSONObject(i).optString("url"))) return;
        if (name == null || name.trim().isEmpty()) {
            int h = Extractor.heightOf(url);
            name = h > 0 ? h + "p" : "مصدر " + (out.length() + 1);
        }
        JSONObject s = new JSONObject().put("name", name.trim()).put("url", url);
        if (ua != null && !ua.isEmpty()) s.put("ua", ua);
        if (referer != null && !referer.isEmpty()) s.put("referer", referer);
        out.put(s);
    }

    private static void collectMovServers(JSONArray out, Object value, String fallbackUa) throws Exception {
        if (value == null || value == JSONObject.NULL) return;
        if (value instanceof String) {
            String s = ((String) value).trim();
            if (s.isEmpty()) return;
            if (s.startsWith("[") || s.startsWith("{")) {
                try { collectMovServers(out, Api.json(s), fallbackUa); return; } catch (Exception ignored) {}
            }
            for (String part : s.split("[\\s,]+")) if (part.startsWith("http")) addMovServer(out, "", part, fallbackUa, null);
            return;
        }
        if (value instanceof JSONArray) {
            JSONArray a = (JSONArray) value;
            for (int i = 0; i < a.length(); i++) collectMovServers(out, a.opt(i), fallbackUa);
            return;
        }
        if (value instanceof JSONObject) {
            JSONObject x = (JSONObject) value;
            String url = x.optString("url", x.optString("link", x.optString("embed_url",
                    x.optString("src", x.optString("file")))));
            if (!url.isEmpty()) {
                String name = x.optString("quality", x.optString("name",
                        x.optString("label", x.optString("title"))));
                String ua = x.optString("user_agent", x.optString("ua", fallbackUa));
                addMovServer(out, name, url, ua, x.optString("referer", x.optString("referrer")));
                return;
            }
            JSONArray names = x.names();
            if (names != null) for (int i = 0; i < names.length(); i++) {
                String k = names.optString(i);
                Object v = x.opt(k);
                if (v instanceof String && ((String) v).startsWith("http")) addMovServer(out, k, (String) v, fallbackUa, null);
                else collectMovServers(out, v, fallbackUa);
            }
        }
    }

    private static final class Page {
        final String body, url, cookies;
        Page(String body, String url, String cookies) { this.body = body; this.url = url; this.cookies = cookies; }
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    private static Page httpPage(String url, String cookies, String referer,
                                 String postJson, String csrf) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", Api.BROWSER_UA);
        c.setRequestProperty("Accept", postJson == null ? "text/html,application/xhtml+xml,*/*" : "application/json");
        if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
        if (referer != null && !referer.isEmpty()) c.setRequestProperty("Referer", referer);
        if (postJson != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            if (csrf != null && !csrf.isEmpty()) c.setRequestProperty("X-CSRF-TOKEN", csrf);
            try { URI u = new URI(url); c.setRequestProperty("Origin", u.getScheme() + "://" + u.getHost()); }
            catch (Exception ignored) {}
            try (OutputStream o = c.getOutputStream()) { o.write(postJson.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        String body = readAll(code >= 200 && code < 400 ? c.getInputStream() : c.getErrorStream());
        if (code < 200 || code >= 400) throw new java.io.IOException("HTTP " + code);
        StringBuilder ck = new StringBuilder(cookies == null ? "" : cookies);
        for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) {
            if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie") || e.getValue() == null) continue;
            for (String v : e.getValue()) {
                String pair = v.split(";", 2)[0].trim();
                if (!pair.isEmpty() && ck.indexOf(pair.split("=", 2)[0] + "=") < 0) {
                    if (ck.length() > 0) ck.append("; ");
                    ck.append(pair);
                }
            }
        }
        return new Page(body, c.getURL().toString(), ck.toString());
    }

    private static String group(String text, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(text);
        return m.find() ? m.group(1).replace("\\/", "/") : "";
    }

    private static String absolute(String base, String url) {
        if (url == null) return "";
        url = url.replace("&amp;", "&").trim();
        if (url.startsWith("//")) return "https:" + url;
        try { return new URI(base).resolve(url).toString(); } catch (Exception e) { return url; }
    }

    private static final Pattern PLAYABLE_HOST = Pattern.compile(
            "(?i)\\b(vinovo|mixdrop|m1xdrop|doodstream|uqload|fastvid|earnvids|voe|content|upbolt|lulustream|savefiles|streamhls|ok)\\b");

    /**
     * The الأميري API returns one signed stream, but the source title page
     * carries the full watch-server list (earnvids, vinovo, uqload, voe, ...)
     * and download entries in the other qualities (e.g. 720 + 480). Add both
     * so Arabic/foreign titles behave like the Turkish source.
     */
    private static void addMyCimaServers(JSONArray out, String slug) {
        if (slug == null || slug.trim().isEmpty()) return;
        String encoded = Uri.encode(slug.trim());
        for (String base : new String[]{"https://mycima2.net", "https://mycima-wecima.net"}) {
            int before = out.length();
            try {
                String watchUrl = base + "/watch/" + encoded;
                Page watch = httpPage(watchUrl, null, base + "/", null, null);
                String serversJson = group(watch.body, "const servers = (\\[.*?\\]);");
                String key = group(watch.body, "const watchResolveKey = \"([^\"]+)\"");
                String csrf = group(watch.body, "const csrfToken = \"([^\"]+)\"");
                String resolveUrl = group(watch.body, "const resolveUrl = \"([^\"]+)\"");
                if (resolveUrl.isEmpty()) resolveUrl = base + "/watch/resolve";
                if (!serversJson.isEmpty() && !key.isEmpty()) {
                    JSONArray servers = new JSONArray(serversJson);
                    for (int i = 0; i < servers.length(); i++) {
                        JSONObject srv = servers.optJSONObject(i);
                        if (srv == null) continue;
                        try {
                            JSONObject body = new JSONObject()
                                    .put("key", key)
                                    .put("token", srv.optString("resolve_token"))
                                    .put("human_signal", JSONObject.NULL);
                            Page resolved = httpPage(resolveUrl, watch.cookies, watch.url, body.toString(), csrf);
                            String mUrl = absolute(watch.url, new JSONObject(resolved.body).optString("url"));
                            if (mUrl.isEmpty()) continue;
                            Page wrapper = httpPage(mUrl, watch.cookies, watch.url, null, null);
                            String embed = "";
                            Matcher frames = Pattern.compile("<iframe[^>]+src=[\"']([^\"']+)[\"']",
                                    Pattern.CASE_INSENSITIVE).matcher(wrapper.body);
                            while (frames.find()) {
                                String candidate = absolute(wrapper.url, frames.group(1));
                                if (!candidate.contains("mycima")) { embed = candidate; break; }
                            }
                            addMovServer(out, srv.optString("name", "سيرفر " + (i + 1)),
                                    embed.isEmpty() ? mUrl : embed, null, watch.url);
                        } catch (Exception ignored) {}
                    }
                }

                // Other qualities live on the download page (720/480/...).
                // Add the playable hosters in qualities other than the watch
                // quality (the highest listed), named with their quality.
                try {
                    String downloadUrl = base + "/download/" + encoded;
                    Page download = httpPage(downloadUrl, watch.cookies, watch.url, null, null);
                    List<String[]> entries = new ArrayList<>();
                    int maxQuality = 0;
                    Matcher anchors = Pattern.compile("<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                            Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(download.body);
                    while (anchors.find()) {
                        String name = anchors.group(2).replaceAll("<[^>]+>", " ")
                                .replace("&amp;", "&").replaceAll("\\s+", " ").trim();
                        int quality = Extractor.heightOf(name);
                        if (quality <= 0 || !PLAYABLE_HOST.matcher(name).find()) continue;
                        String href = absolute(download.url, anchors.group(1));
                        if (!href.contains("/m/")) continue;
                        entries.add(new String[]{name, href, String.valueOf(quality)});
                        if (quality > maxQuality) maxQuality = quality;
                    }
                    Set<String> seenNames = new HashSet<>();
                    int added = 0;
                    for (String[] e : entries) {
                        int quality = Integer.parseInt(e[2]);
                        if (out.length() > before && quality == maxQuality) continue;
                        String host = e[0].replaceAll("(?i)\\b(2160|1440|1080|720|576|480|360|270|240)p?\\b", "")
                                .replace(".", " ").replaceAll("\\s+", " ").trim();
                        String label = host + " • " + quality + "p";
                        if (!seenNames.add(label.toLowerCase()) || added >= 10) continue;
                        int oldLength = out.length();
                        addMovServer(out, label, e[1], null, download.url);
                        if (out.length() > oldLength) added++;
                    }
                } catch (Exception ignored) {}
            } catch (Exception ignored) {}
            if (out.length() > before) return;
        }
    }

    /** Movies-source stream: signed and short-lived, so never cached. */
    public static JSONArray movServers(String realId) throws Exception {
        return movServers(realId, null);
    }

    public static JSONArray movServers(String realId, String slug) throws Exception {
        JSONObject j = Api.obj(Api.fetch(Api.MOV + "?action=stream&realid=" + Api.enc(realId), null));
        JSONArray out = new JSONArray();
        String ua = j.optString("user_agent");
        addMovServer(out, "الأميري", j.optString("url"), ua, j.optString("referer"));
        // The API has used several names/shapes for the extra qualities and
        // servers over time; collect all of them instead of assuming one key.
        for (String key : new String[]{"download_links_list", "download_links", "servers",
                "sources", "qualities", "links"}) {
            collectMovServers(out, j.opt(key), ua);
        }
        addMyCimaServers(out, slug);
        return out;
    }

    /** Episodes of one season of the Movies source: [{id, n}] sorted by number. */
    public static JSONArray movSeasonEpisodes(String seasonSlug, boolean force) throws Exception {
        JSONObject d = Api.obj(Api.get(Api.MOV + "?action=posts&season_slug=" + Api.enc(seasonSlug) + "&page=1&per_page=100", force));
        JSONArray a = d.optJSONArray("posts");
        List<JSONObject> list = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i); if (p == null) continue;
            JSONObject meta = p.optJSONObject("meta");
            String n = meta != null ? meta.optString("number") : "";
            if (n.isEmpty()) { Matcher m = Pattern.compile("الحلقة\\s*(\\d+)").matcher(p.optString("title")); n = m.find() ? m.group(1) : String.valueOf(i + 1); }
            list.add(new JSONObject().put("id", p.optString("realid", p.optString("id"))).put("n", n)
                    .put("slug", p.optString("wecima_slug")));
        }
        Collections.sort(list, (x, y) -> num(x.optString("n")) - num(y.optString("n")));
        JSONArray out = new JSONArray(); for (JSONObject o : list) out.put(o);
        return out;
    }

    public static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; }
    }

    interface Fetch { JSONArray get() throws Exception; }

    public static void playKr(Activity a, String epId, String title, JSONObject ctx) { launch(a, title, () -> krServers(epId), ctx, epId); }
    public static void playMov(Activity a, String realId, String title, JSONObject ctx) { playMov(a, realId, null, title, ctx); }
    public static void playMov(Activity a, String realId, String slug, String title, JSONObject ctx) {
        launch(a, title, () -> movServers(realId, slug), ctx, realId);
    }

    @SuppressWarnings("deprecation")
    private static void launch(Activity a, String title, Fetch f, JSONObject ctx, String curId) {
        ProgressDialog d = new ProgressDialog(a);
        d.setMessage("جاري تجهيز سيرفرات المشاهدة...");
        d.setCancelable(true);
        d.show();
        Api.IO.execute(() -> {
            try {
                JSONArray out = f.get();
                a.runOnUiThread(() -> {
                    if (d.isShowing()) d.dismiss(); else return;
                    if (out.length() == 0) { Toast.makeText(a, "لا توجد سيرفرات تشغيل لهذا العمل", Toast.LENGTH_LONG).show(); return; }
                    try { if (ctx != null) ctx.put("cur", curId); } catch (Exception ignored) {}
                    PlayerActivity.start(a, title, out, ctx);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> { d.dismiss(); Toast.makeText(a, "تعذر جلب السيرفرات: " + e.getMessage(), Toast.LENGTH_LONG).show(); });
            }
        });
    }
}
