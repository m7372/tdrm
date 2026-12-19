package com.alameere.drama;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Content sources. Each loader returns one page of posters. */
public final class Data {
    public interface Loader { List<Item> load(int page, boolean force) throws Exception; }

    public static final String K_KR_LATEST = "krLatest", K_KR_SERIES = "krSeries", K_MOV_LATEST = "movLatest",
            K_MOV_CAT = "movCat", K_SEARCH = "search";

    public static final String[] HOME_CATS = {"مسلسلات تركية", "مسلسلات عربي", "افلام اجنبي", "افلام عربي",
            "مسلسلات اسيوية", "مسلسلات مدبلجة", "مسلسلات انمي", "افلام هندي", "افلام اسيوية", "افلام انمي"};

    public static Loader of(String kind, String arg) {
        switch (kind) {
            case K_KR_LATEST:
                return (p, f) -> p > 1 ? Collections.<Item>emptyList() : Item.krEpisodes(Api.obj(Api.get(Api.KR + "?action=lastep", f)));
            case K_KR_SERIES:
                return (p, f) -> p > 1 ? Collections.<Item>emptyList() : Item.krSeries(Api.obj(Api.get(Api.KR, f)));
            case K_MOV_LATEST:
                return (p, f) -> Item.movPosts(Api.obj(Api.get(Api.MOV + "?action=posts&page=" + p + "&per_page=30", f)));
            case K_MOV_CAT:
                return (p, f) -> Item.movPosts(Api.obj(Api.get(Api.MOV + "?action=posts&page=" + p + "&per_page=30&category=" + Api.enc(arg), f)));
            case K_SEARCH:
            default:
                return (p, f) -> {
                    List<Item> out = new ArrayList<>();
                    if (p == 1) {
                        try { out.addAll(Item.krSeries(Api.obj(Api.get(Api.KR + "?q=" + Api.enc(arg), f)))); } catch (Exception ignored) {}
                    }
                    try { out.addAll(Item.movPosts(Api.obj(Api.get(Api.MOV + "?action=posts&page=" + p + "&per_page=30&search=" + Api.enc(arg), f)))); }
                    catch (Exception e) { if (out.isEmpty() && p == 1) throw e; }
                    return out;
                };
        }
    }

    public static boolean paged(String kind) { return !kind.equals(K_KR_LATEST) && !kind.equals(K_KR_SERIES); }
}
