package com.alameere.drama;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * قرمزي direct site source (krmzi.org), replacing the suspended
 * api.dfkz.site service. WordPress site: /episode/{slug}/ and
 * /series/{slug}/ pages, episode pages carry embed iframes.
 */
public final class Krmzi {
    public static final String BASE = "https://krmzi.org";
    private static final String[] MIRRORS = {"https://krmzi.org", "https://qrmzi.tv"};

    private static final Pattern ANCHOR = Pattern.compile(
            "<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern IMG = Pattern.compile(
            "(?:data-src|data-lazy-src|data-original|src)=[\"']([^\"']+\\.(?:jpg|jpeg|png|webp)[^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern SRCSET = Pattern.compile(
            "(?:data-srcset|srcset)=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern BGIMG = Pattern.compile(
            "background(?:-image)?\\s*:[^;]*url\\(['\"]?([^)'\"]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_ATTR = Pattern.compile("title=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern IFRAME = Pattern.compile(
            "<iframe\\b[^>]*(?:data-src|src)=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern EP_NUM = Pattern.compile("الحلقة\\s*(\\d+)");

    private static String page(String path) throws Exception {
        Exception last = null;
        for (String base : MIRRORS) {
            try {
                String html = Api.fetch(base + path, null);
                if (html != null && html.length() > 2000) return html;
            } catch (Exception e) { last = e; }
        }
        throw last != null ? last : new java.io.IOException("تعذر الوصول إلى قرمزي");
    }

    private static String strip(String html) {
        return html.replaceAll("<[^>]+>", " ")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
                .replaceAll("\\s+", " ").trim();
    }

    private static String abs(String url) {
        if (url.startsWith("//")) return "https:" + url;
        if (url.startsWith("/")) return BASE + url;
        return url;
    }

    private static java.util.Map<String, String> cssBackgrounds(String html) {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        Matcher st = Pattern.compile("<style[^>]*>(.*?)</style>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        while (st.find()) {
            Matcher rule = Pattern.compile("\\.([A-Za-z0-9_-]+)[^{]*\\{[^}]*url\\(['\"]?([^)'\"]+)", Pattern.CASE_INSENSITIVE).matcher(st.group(1));
            while (rule.find()) map.put(rule.group(1), rule.group(2));
        }
        return map;
    }

    private static List<Item> parseCards(String html, String kind) {
        java.util.Map<String, String> cssBg = cssBackgrounds(html);
        List<Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = ANCHOR.matcher(html);
        while (m.find()) {
            String href = abs(m.group(1).replace("&amp;", "&"));
            boolean ep = href.contains("/episode/");
            boolean ser = href.contains("/series/");
            if ("episode".equals(kind) && !ep) continue;
            if ("series".equals(kind) && !ser) continue;
            if (!ep && !ser) continue;
            String slug = href.replaceAll(".*/e?pi?s?o?d?e?/?", "");
            if (href.endsWith("/episode/") || href.endsWith("/series/")) continue;
            if (!seen.add(href)) continue;
            String inner = m.group(2);
            String title = "";
            Matcher t = TITLE_ATTR.matcher(m.group(0));
            if (t.find()) title = strip(t.group(1));
            if (title.isEmpty()) title = strip(inner);
            if (title.isEmpty() || title.length() < 3) continue;
            String img = "";
            // Poster may sit inside the anchor, or in the card around it.
            int from = Math.max(0, m.start() - 1200);
            int to = Math.min(html.length(), m.end() + 400);
            String around = html.substring(from, to);
            Matcher im = IMG.matcher(inner);
            if (im.find()) img = abs(im.group(1));
            if (img.isEmpty()) { Matcher ss = SRCSET.matcher(around); if (ss.find()) img = abs(ss.group(1).trim().split("\\s+")[0]); }
            if (img.isEmpty()) { Matcher bg = BGIMG.matcher(around); if (bg.find()) img = abs(bg.group(1)); }
            if (img.isEmpty()) {
                Matcher all = IMG.matcher(around);
                String last = "";
                while (all.find()) { if (all.start() + from <= m.start()) last = all.group(1); }
                if (!last.isEmpty()) img = abs(last);
            }
            if (img.isEmpty() && !cssBg.isEmpty()) {
                Matcher cls = Pattern.compile("class=[\"']([^\"']+)[\"']").matcher(around);
                while (cls.find() && img.isEmpty()) {
                    for (String c : cls.group(1).split("\\s+")) {
                        if (cssBg.containsKey(c)) { img = abs(cssBg.get(c)); break; }
                    }
                }
            }
            if (img.contains("data:image") || img.endsWith(".svg")) img = "";
            Item it = new Item();
            it.type = ep ? Item.KR_EPISODE : Item.KR_SERIES;
            it.id = href;
            it.title = title;
            it.image = img;
            Matcher n = EP_NUM.matcher(title);
            if (ep && n.find()) it.badge = "الحلقة " + n.group(1);
            out.add(it);
            if (out.size() >= 60) break;
        }
        return out;
    }

    public static List<Item> latest() throws Exception {
        List<Item> out = parseCards(page("/"), "episode");
        if (out.isEmpty()) out = parseCards(page("/episode/"), "episode");
        return out;
    }

    public static List<Item> series() throws Exception {
        List<Item> out = parseCards(page("/series-list/"), "series");
        if (out.isEmpty()) out = parseCards(page("/series/"), "series");
        return out;
    }

    public static List<Item> search(String q) throws Exception {
        return parseCards(page("/?s=" + Api.enc(q)), "any");
    }

    /** Series page: story, cover and episode links [{id=url, n}]. */
    public static JSONObject seriesDetails(String url) throws Exception {
        String path = url.startsWith("http") ? url.replaceFirst("https?://[^/]+", "") : url;
        String html = page(path);
        JSONObject d = new JSONObject();
        Matcher og = Pattern.compile("property=[\"']og:image[\"'][^>]*content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        if (og.find()) d.put("cover", abs(og.group(1)));
        Matcher desc = Pattern.compile("property=[\"']og:description[\"'][^>]*content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        if (desc.find()) d.put("story", strip(desc.group(1)));
        JSONArray eps = new JSONArray();
        Set<String> seen = new HashSet<>();
        Matcher m = ANCHOR.matcher(html);
        while (m.find()) {
            String href = abs(m.group(1).replace("&amp;", "&"));
            if (!href.contains("/episode/") || href.endsWith("/episode/")) continue;
            if (!seen.add(href)) continue;
            String text = strip(m.group(2));
            Matcher n = EP_NUM.matcher(text + " " + href);
            eps.put(new JSONObject().put("id", href).put("episode_number", n.find() ? n.group(1) : String.valueOf(eps.length() + 1)));
        }
        d.put("episodes", eps);
        return d;
    }

    /** Episode page embed servers. */
    public static JSONArray servers(String url) throws Exception {
        String path = url.startsWith("http") ? url.replaceFirst("https?://[^/]+", "") : url;
        String html = page(path);
        JSONArray out = new JSONArray();
        Set<String> seen = new HashSet<>();
        Matcher m = IFRAME.matcher(html);
        while (m.find()) {
            String src = abs(m.group(1).replace("&amp;", "&"));
            if (!src.startsWith("http") || src.contains("krmzi") || src.contains("qrmzi")) continue;
            if (src.contains("youtube") || src.contains("facebook") || src.contains("google")) continue;
            if (!seen.add(src)) continue;
            String host = src.replaceFirst("https?://([^/]+).*", "$1");
            out.put(new JSONObject().put("name", host).put("url", src).put("referer", BASE + path));
        }
        return out;
    }
}
