package com.alameere.drama;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns an embed page into a direct HLS/MP4 link (handles packed JS and one nested iframe). */
public final class Extractor {
    public static final class Resolved {
        public final String url, ua, referer;
        Resolved(String url, String ua, String referer) { this.url = url; this.ua = ua; this.referer = referer; }
    }

    private static final Pattern PACKED = Pattern.compile("\\}\\('(.*?)',\\s*(\\d+),\\s*(\\d+),\\s*'(.*?)'\\.split\\('\\|'\\)", Pattern.DOTALL);
    private static final Pattern M3U8 = Pattern.compile("https?://[^\"'\\s\\\\<>]+?\\.m3u8[^\"'\\s\\\\<>]*");
    private static final Pattern MP4 = Pattern.compile("https?://[^\"'\\s\\\\<>]+?\\.mp4[^\"'\\s\\\\<>]*");
    private static final Pattern IFRAME = Pattern.compile("<iframe[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    public static boolean isDirect(String u) {
        String l = u.toLowerCase();
        return l.contains(".m3u8") || l.contains(".mp4") || l.contains(".mpd");
    }

    public static Resolved resolve(String url, String ua) throws Exception {
        if (url.startsWith("//")) url = "https:" + url;
        if (isDirect(url)) return new Resolved(url, ua == null || ua.isEmpty() ? Api.BROWSER_UA : ua, null);
        return fromPage(url, null, 0);
    }

    private static Resolved fromPage(String url, String parent, int depth) throws Exception {
        URI uri = new URI(url);
        String origin = uri.getScheme() + "://" + uri.getHost() + "/";
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", Api.BROWSER_UA);
        h.put("Referer", parent != null ? parent : origin);
        String html = Api.fetch(url, h).replace("\\/", "/");
        StringBuilder text = new StringBuilder(html);
        Matcher m = PACKED.matcher(html);
        while (m.find()) {
            try { text.append('\n').append(unpack(m.group(1), Integer.parseInt(m.group(2)), m.group(4).split("\\|", -1))); }
            catch (Exception ignored) {}
        }
        String all = text.toString().replace("\\/", "/");
        Matcher f = M3U8.matcher(all);
        if (f.find()) return new Resolved(f.group(), Api.BROWSER_UA, origin);
        f = MP4.matcher(all);
        if (f.find()) return new Resolved(f.group(), Api.BROWSER_UA, origin);
        if (depth < 2) {
            Matcher fr = IFRAME.matcher(html);
            while (fr.find()) {
                String src = fr.group(1);
                if (src.startsWith("//")) src = "https:" + src;
                else if (src.startsWith("/")) src = uri.getScheme() + "://" + uri.getHost() + src;
                if (!src.startsWith("http")) continue;
                try { Resolved r = fromPage(src, url, depth + 1); if (r != null) return r; } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private static String unpack(String p, int a, String[] k) {
        Matcher m = Pattern.compile("\\b\\w+\\b").matcher(p);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String w = m.group();
            int i = unbase(w, a);
            String r = (i >= 0 && i < k.length && !k[i].isEmpty()) ? k[i] : w;
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static int unbase(String s, int a) {
        String d = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        long n = 0;
        for (char ch : s.toCharArray()) {
            int v = d.indexOf(ch);
            if (v < 0 || v >= a) return -1;
            n = n * a + v;
            if (n > Integer.MAX_VALUE) return -1;
        }
        return (int) n;
    }
}
