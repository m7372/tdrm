package com.alameere.drama;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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

    /** Movies-source stream: signed and short-lived, so never cached. */
    public static JSONArray movServers(String realId) throws Exception {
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
            list.add(new JSONObject().put("id", p.optString("realid", p.optString("id"))).put("n", n));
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
    public static void playMov(Activity a, String realId, String title, JSONObject ctx) { launch(a, title, () -> movServers(realId), ctx, realId); }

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
