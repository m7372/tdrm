import Foundation

struct Item: Identifiable, Hashable {
    enum Kind: String { case krSeries, krEpisode, mov }
    var kind: Kind
    var key: String
    var title: String
    var image: String
    var badge = ""
    var ribbon = ""
    var raw: NSDictionary = [:]
    var id: String { kind.rawValue + "-" + key }
    var json: J { raw as? J ?? [:] }

    static func clean(_ t: String) -> String {
        var s = t.replacingOccurrences(of: "^مسلسل\\s+", with: "", options: .regularExpression)
        s = s.replacingOccurrences(of: "^فيلم\\s+", with: "", options: .regularExpression)
        for w in [" اون لاين", " مترجمة", " مترجم"] { s = s.replacingOccurrences(of: w, with: "") }
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func krSeries(_ d: J) -> [Item] {
        d.a("series").map { Item(kind: .krSeries, key: $0.s("id"), title: $0.s("title"), image: $0.s("image"), raw: $0 as NSDictionary) }
    }

    static func krEpisodes(_ d: J) -> [Item] {
        d.a("episodes").map {
            Item(kind: .krEpisode, key: $0.s("id"), title: $0.s("title"), image: $0.s("image"),
                 badge: $0.s("episode").replacingOccurrences(of: "الحلقه", with: "الحلقة"),
                 ribbon: $0.s("ribbon"), raw: $0 as NSDictionary)
        }
    }

    static func movPosts(_ d: J) -> [Item] {
        d.a("posts").map { j in
            var badge = ""
            if let q = j.o("terms")?.a("quality").first {
                badge = q.s("name").replacingOccurrences(of: " WEB-DL", with: "").replacingOccurrences(of: " BluRay", with: "")
            }
            var ribbon = ""
            if let n = j.o("meta")?.s("number"), !n.isEmpty { ribbon = "حلقة " + n }
            let rid = j.s("realid")
            return Item(kind: .mov, key: rid.isEmpty ? j.s("id") : rid, title: j.s("title"), image: j.s("thumbnail"),
                        badge: badge, ribbon: ribbon, raw: j as NSDictionary)
        }
    }
}

func num(_ s: String) -> Int { Int(s.filter { $0.isASCII && $0.isNumber }) ?? 0 }

enum Feed: Hashable {
    case krLatest, krSeries, movLatest, movCat(String), search(String)

    static let homeCats = ["مسلسلات تركية", "مسلسلات عربي", "افلام اجنبي", "افلام عربي", "مسلسلات اسيوية",
                           "مسلسلات مدبلجة", "مسلسلات انمي", "افلام هندي", "افلام اسيوية", "افلام انمي"]

    var paged: Bool {
        switch self { case .krLatest, .krSeries: return false; default: return true }
    }

    func load(page: Int, force: Bool) async throws -> [Item] {
        switch self {
        case .krLatest:
            return page > 1 ? [] : Item.krEpisodes(try await Api.obj(Api.kr + "?action=lastep", force: force))
        case .krSeries:
            return page > 1 ? [] : Item.krSeries(try await Api.obj(Api.kr, force: force))
        case .movLatest:
            return Item.movPosts(try await Api.obj(Api.mov + "?action=posts&page=\(page)&per_page=30", force: force))
        case .movCat(let c):
            return Item.movPosts(try await Api.obj(Api.mov + "?action=posts&page=\(page)&per_page=30&category=" + Api.enc(c), force: force))
        case .search(let q):
            var out: [Item] = []
            if page == 1, let r = try? await Api.obj(Api.kr + "?q=" + Api.enc(q), force: force) { out += Item.krSeries(r) }
            do {
                out += Item.movPosts(try await Api.obj(Api.mov + "?action=posts&page=\(page)&per_page=30&search=" + Api.enc(q), force: force))
            } catch {
                if out.isEmpty && page == 1 { throw error }
            }
            return out
        }
    }
}

/// One playable episode (or a film).
struct Ep: Identifiable, Hashable {
    enum Src: String { case kr, mov }
    var src: Src
    var key: String
    var n: String = ""
    var id: String { src.rawValue + key }
    var label: String { n.isEmpty ? "" : "الحلقة " + n }
    var seen: Bool { UserDefaults.standard.bool(forKey: "seen_" + key) }
}

struct PlayRequest: Identifiable {
    let id = UUID()
    var title: String
    var eps: [Ep]
    var index: Int
}

struct Server: Identifiable, Hashable {
    let id = UUID()
    var name: String
    var url: String
    var ua: String = ""
}

struct Season: Hashable {
    var slug: String
    var name: String
}

enum Sources {
    static func rank(_ url: String) -> Int {
        let u = url.lowercased()
        if ["arabhd", "arabveturk", "iplayerhls", "artrk"].contains(where: { u.contains($0) }) { return 0 }
        if u.contains("anaplayer") || u.contains("cdnplus") { return 1 }
        if u.contains("ok.ru") || u.contains("mail.ru") { return 3 }
        return 2
    }

    static func servers(_ ep: Ep) async throws -> [Server] {
        switch ep.src {
        case .kr:
            let j = try await Api.obj(Api.kr + "ep.php?epid=" + Api.enc(ep.key), force: false)
            var list: [(Int, Server)] = []
            for (i, x) in j.a("servers").enumerated() {
                var u = x.s("embed_url")
                if u.isEmpty { u = x.s("url") }
                if u.hasPrefix("//") { u = "https:" + u }
                if u.isEmpty { continue }
                let n = x.s("name")
                list.append((i, Server(name: n.isEmpty ? "سيرفر \(i + 1)" : n, url: u)))
            }
            return list.sorted { (rank($0.1.url), $0.0) < (rank($1.1.url), $1.0) }.map { $0.1 }
        case .mov:
            // Signed, short-lived link: never cached.
            let d = try await Api.fetch(Api.mov + "?action=stream&realid=" + Api.enc(ep.key))
            let j = (try? JSONSerialization.jsonObject(with: d)) as? J ?? [:]
            var out: [Server] = []
            let url = j.s("url")
            if !url.isEmpty { out.append(Server(name: "الأميري HD", url: url, ua: j.s("user_agent"))) }
            for (i, x) in j.a("download_links_list").enumerated() {
                var u = x.s("url"); if u.isEmpty { u = x.s("link") }
                var n = x.s("quality"); if n.isEmpty { n = x.s("name") }
                if !u.isEmpty && u != url { out.append(Server(name: n.isEmpty ? "مصدر \(i + 2)" : n, url: u)) }
            }
            return out
        }
    }

    static func movSeasons(_ seriesSlug: String, force: Bool) async throws -> [Season] {
        let o = try await Api.get(Api.mov + "?action=seasons&series_slug=" + Api.enc(seriesSlug), force: force)
        let arr = (o as? [Any]) ?? ((o as? J)?["data"] as? [Any]) ?? []
        return arr.compactMap { $0 as? J }.enumerated().map { i, s in
            let n = s.s("name")
            return Season(slug: s.s("slug"), name: n.isEmpty ? "الموسم \(i + 1)" : n)
        }.filter { !$0.slug.isEmpty }
    }

    static func movSeasonEpisodes(_ slug: String, force: Bool) async throws -> [Ep] {
        let d = try await Api.obj(Api.mov + "?action=posts&season_slug=" + Api.enc(slug) + "&page=1&per_page=100", force: force)
        let eps: [Ep] = d.a("posts").enumerated().map { i, p in
            var n = p.o("meta")?.s("number") ?? ""
            if n.isEmpty {
                let t = p.s("title")
                if let r = t.range(of: "الحلقة\\s*\\d+", options: .regularExpression) { n = String(num(String(t[r]))) }
                else { n = String(i + 1) }
            }
            let rid = p.s("realid")
            return Ep(src: .mov, key: rid.isEmpty ? p.s("id") : rid, n: n)
        }
        return eps.sorted { num($0.n) < num($1.n) }
    }
}
