package com.alameere.drama;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns an embed page into a direct HLS/MP4 link (handles packed JS and one nested iframe). */
public final class Extractor {
    public static final class Resolved {
        public final String url, ua, referer;
        Resolved(String url, String ua, String referer) { this.url = url; this.ua = ua; this.referer = referer; }
    }

    /** One quality/server entry of an HLS master playlist. */
    public static final class Variant {
        public final int w, h; public final long bw;
        public final String url, name;
        Variant(int w, int h, long bw, String url, String name) {
            this.w = w; this.h = h; this.bw = bw; this.url = url; this.name = name;
        }
    }

    private static final Pattern RES = Pattern.compile("RESOLUTION=(\\d+)x(\\d+)");
    private static final Pattern BWP = Pattern.compile("(?:^|[,\\s])(?:AVERAGE-)?BANDWIDTH=(\\d+)");
    private static final Pattern NAME = Pattern.compile("(?:NAME|QUALITY)=\"([^\"]+)\"|(?:NAME|QUALITY)=([^,\\s]+)");
    private static final Pattern HEIGHT = Pattern.compile("(?i)(?:^|[^0-9])(2160|1440|1080|720|576|480|360|270|240)p?(?:[^0-9]|$)");

    public static int heightOf(String s) {
        if (s == null) return 0;
        Matcher r = RES.matcher(s);
        if (r.find()) return Integer.parseInt(r.group(2));
        Matcher m = HEIGHT.matcher(s);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static String originOf(String url) {
        try {
            URI u = new URI(url);
            return u.getScheme() + "://" + u.getHost() + "/";
        } catch (Exception e) { return null; }
    }

    private static String fetchPlaylist(Resolved r) {
        String ua = r.ua == null || r.ua.isEmpty() ? Api.BROWSER_UA : r.ua;
        String referer = r.referer == null || r.referer.isEmpty() ? originOf(r.url) : r.referer;
        // Some CDNs (govid included) reject the playlist without the player's
        // Referer/Origin, and some reject the stream's token User-Agent here.
        // Try the combinations that can legitimately describe this playback.
        String[][] attempts = {
                {ua, referer},
                {Api.BROWSER_UA, referer},
                {ua, null},
                {Api.BROWSER_UA, null},
        };
        for (String[] a : attempts) {
            try {
                Map<String, String> h = new HashMap<>();
                h.put("User-Agent", a[0]);
                if (a[1] != null) {
                    h.put("Referer", a[1]);
                    String origin = originOf(a[1]);
                    if (origin != null) h.put("Origin", origin.substring(0, origin.length() - 1));
                }
                String body = Api.fetch(r.url, h);
                if (body != null && body.contains("#EXT-X-STREAM-INF")) return body;
            } catch (Exception ignored) {}
        }
        return null;
    }

    /** Reads the master playlist and lists every quality/server entry, best first. */
    public static List<Variant> variants(Resolved r) {
        List<Variant> out = new ArrayList<>();
        if (r == null || !r.url.toLowerCase().contains(".m3u8")) return out;
        String body = fetchPlaylist(r);
        if (body == null) return out;
        String attrs = null;
        for (String raw : body.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                attrs = line.substring("#EXT-X-STREAM-INF:".length());
                continue;
            }
            if (attrs == null || line.isEmpty() || line.startsWith("#")) continue;
            String uri = line;
            try { uri = new URI(r.url).resolve(line).toString(); } catch (Exception ignored) {}
            int w = 0, hh = 0;
            Matcher rs = RES.matcher(attrs);
            if (rs.find()) { w = Integer.parseInt(rs.group(1)); hh = Integer.parseInt(rs.group(2)); }
            Matcher b = BWP.matcher(attrs);
            long bw = b.find() ? Long.parseLong(b.group(1)) : 0;
            String name = "";
            Matcher n = NAME.matcher(attrs);
            if (n.find()) name = n.group(1) != null ? n.group(1) : n.group(2);
            if (hh <= 0) hh = heightOf(name);
            if (hh <= 0) hh = heightOf(uri);
            boolean dup = false;
            for (Variant v : out) if (v.url.equals(uri) && v.h == hh && v.bw == bw) { dup = true; break; }
            if (!dup) out.add(new Variant(w, hh, bw, uri, name));
            attrs = null;
        }
        Collections.sort(out, (a, b) -> a.h != b.h ? b.h - a.h : Long.compare(b.bw, a.bw));
        return out;
    }

    private static final Pattern PACKED = Pattern.compile("\\}\\('(.*?)',\\s*(\\d+),\\s*(\\d+),\\s*'(.*?)'\\.split\\('\\|'\\)", Pattern.DOTALL);
    private static final Pattern M3U8 = Pattern.compile("https?://[^\"'\\s\\\\<>]+?\\.m3u8[^\"'\\s\\\\<>]*");
    private static final Pattern MP4 = Pattern.compile("https?://[^\"'\\s\\\\<>]+?\\.mp4[^\"'\\s\\\\<>]*");
    private static final Pattern IFRAME = Pattern.compile("<iframe[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern FILE_FIELD = Pattern.compile("(?i)(?:file|src|hls|hlsManifestUrl|manifest|stream|url)\\s*[\"']?\\s*[:=]\\s*[\"']((?:https?:)?//[^\"']+?\\.(?:m3u8|mp4)[^\"']*)[\"']");
    private static final Pattern B64 = Pattern.compile("[A-Za-z0-9+/=_-]{80,}");
    private static final Pattern ATOB = Pattern.compile("atob\\(\\s*[\"']([A-Za-z0-9+/=]+)[\"']\\s*\\)");
    private static final Pattern UNICODE_ESC = Pattern.compile("\\\\u([0-9a-fA-F]{4})");
    private static final Pattern PASS_MD5 = Pattern.compile("(/pass_md5/[^\"'\\s<>]+)");

    private static String unescape(String s) {
        String out = s.replace("\\/", "/").replace("&amp;", "&").replace("\\\"", "\"");
        Matcher m = UNICODE_ESC.matcher(out);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        m.appendTail(sb);
        return sb.toString();
    }

    private static String b64decode(String s) {
        try {
            String t = s.replace('-', '+').replace('_', '/');
            while (t.length() % 4 != 0) t += "=";
            return new String(android.util.Base64.decode(t, android.util.Base64.DEFAULT), "UTF-8");
        } catch (Exception e) { return ""; }
    }

    /** Expands a page with its packed JS, base64 blobs and atob() payloads decoded. */
    private static String expand(String html) {
        StringBuilder text = new StringBuilder(unescape(html));
        Matcher m = PACKED.matcher(html);
        while (m.find()) {
            try { text.append('\n').append(unpack(m.group(1), Integer.parseInt(m.group(2)), m.group(4).split("\\|", -1))); }
            catch (Exception ignored) {}
        }
        String base = text.toString();
        Matcher a = ATOB.matcher(base);
        while (a.find()) text.append('\n').append(b64decode(a.group(1)));
        Matcher b = B64.matcher(base);
        int tried = 0;
        while (b.find() && tried < 40) {
            String blob = b.group();
            if (blob.length() > 20000) continue;
            tried++;
            String dec = b64decode(blob);
            if (dec.contains(".m3u8") || dec.contains(".mp4") || dec.contains("http")) text.append('\n').append(dec);
            // Some hosters double-encode or reverse the payload.
            String rev = b64decode(new StringBuilder(blob).reverse().toString());
            if (rev.contains(".m3u8") || rev.contains(".mp4")) text.append('\n').append(rev);
        }
        return unescape(text.toString());
    }

    private static String findDirect(String all) {
        Matcher f = M3U8.matcher(all);
        if (f.find()) return f.group();
        f = FILE_FIELD.matcher(all);
        if (f.find()) {
            String u = f.group(1);
            return u.startsWith("//") ? "https:" + u : u;
        }
        f = MP4.matcher(all);
        if (f.find()) return f.group();
        return null;
    }

    /** doodstream/playmogo: the page hands out a /pass_md5/ token URL. */
    private static Resolved dood(String url, String html, String origin) {
        Matcher m = PASS_MD5.matcher(html);
        if (!m.find()) return null;
        try {
            URI uri = new URI(url);
            String passUrl = uri.getScheme() + "://" + uri.getHost() + m.group(1);
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", Api.BROWSER_UA);
            h.put("Referer", url);
            String base = Api.fetch(passUrl, h).trim();
            if (!base.startsWith("http")) return null;
            String token = m.group(1).substring(m.group(1).lastIndexOf('/') + 1);
            String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
            StringBuilder rnd = new StringBuilder();
            java.util.Random r = new java.util.Random();
            for (int i = 0; i < 10; i++) rnd.append(chars.charAt(r.nextInt(chars.length())));
            String direct = base + rnd + "?token=" + token + "&expiry=" + System.currentTimeMillis();
            return new Resolved(direct, Api.BROWSER_UA, origin);
        } catch (Exception e) { return null; }
    }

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
        String html = Api.fetch(url, h);
        Resolved d = dood(url, html, origin);
        if (d != null) return d;
        String direct = findDirect(expand(html));
        if (direct != null) return new Resolved(direct, Api.BROWSER_UA, origin);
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
