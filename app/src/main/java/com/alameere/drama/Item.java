package com.alameere.drama;

import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class Item {
    public static final String KR_SERIES = "krSeries", KR_EPISODE = "krEpisode", MOV = "mov";
    public String type, id, title, image, badge = "", ribbon = "", raw = "{}";

    public static String clean(String t) {
        if (t == null) return "";
        return t.replaceFirst("^مسلسل\\s+", "").replaceFirst("^فيلم\\s+", "")
                .replace(" اون لاين", "").replace(" مترجمة", "").replace(" مترجم", "").trim();
    }

    public static List<Item> krSeries(JSONObject d) {
        List<Item> l = new ArrayList<>();
        JSONArray a = d.optJSONArray("series");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i); if (j == null) continue;
            Item it = new Item(); it.type = KR_SERIES; it.id = j.optString("id"); it.title = j.optString("title");
            it.image = j.optString("image"); it.raw = j.toString(); l.add(it);
        }
        return l;
    }

    public static List<Item> krEpisodes(JSONObject d) {
        List<Item> l = new ArrayList<>();
        JSONArray a = d.optJSONArray("episodes");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i); if (j == null) continue;
            Item it = new Item(); it.type = KR_EPISODE; it.id = j.optString("id"); it.title = j.optString("title");
            it.image = j.optString("image"); it.badge = j.optString("episode").replace("الحلقه", "الحلقة");
            it.ribbon = j.optString("ribbon"); it.raw = j.toString(); l.add(it);
        }
        return l;
    }

    public static List<Item> movPosts(JSONObject d) {
        List<Item> l = new ArrayList<>();
        JSONArray a = d.optJSONArray("posts");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i); if (j == null) continue;
            Item it = new Item(); it.type = MOV; it.id = j.optString("realid", j.optString("id"));
            it.title = j.optString("title"); it.image = j.optString("thumbnail");
            JSONObject terms = j.optJSONObject("terms");
            if (terms != null) {
                JSONArray q = terms.optJSONArray("quality");
                if (q != null && q.length() > 0) it.badge = q.optJSONObject(0).optString("name").replace(" WEB-DL", "").replace(" BluRay", "");
            }
            JSONObject meta = j.optJSONObject("meta");
            if (meta != null && !meta.optString("number").isEmpty()) it.ribbon = "حلقة " + meta.optString("number");
            it.raw = j.toString(); l.add(it);
        }
        return l;
    }

    public void put(Intent i) {
        i.putExtra("type", type); i.putExtra("id", id); i.putExtra("title", title);
        i.putExtra("image", image); i.putExtra("badge", badge); i.putExtra("raw", raw);
    }

    public static Item from(Intent i) {
        Item it = new Item(); it.type = i.getStringExtra("type"); it.id = i.getStringExtra("id");
        it.title = i.getStringExtra("title"); it.image = i.getStringExtra("image");
        it.badge = i.getStringExtra("badge"); if (it.badge == null) it.badge = ""; it.raw = i.getStringExtra("raw");
        if (it.raw == null) it.raw = "{}";
        return it;
    }
}
