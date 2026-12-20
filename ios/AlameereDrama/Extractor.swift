import Foundation

struct Resolved {
    var url: String
    var ua: String
    var referer: String?
}

/// One quality of an HLS master playlist.
struct Variant: Hashable {
    var w: Int
    var h: Int
    var bw: Double
}

/// Turns an embed page into a direct HLS/MP4 link (handles packed JS and nested iframes).
enum Extractor {
    private static func re(_ p: String, _ o: NSRegularExpression.Options = []) -> NSRegularExpression {
        try! NSRegularExpression(pattern: p, options: o)
    }
    private static let packed = re(#"\}\('(.*?)',\s*(\d+),\s*(\d+),\s*'(.*?)'\.split\('\|'\)"#, [.dotMatchesLineSeparators])
    private static let m3u8 = re(#"https?://[^"'\s\\<>]+?\.m3u8[^"'\s\\<>]*"#)
    private static let mp4 = re(#"https?://[^"'\s\\<>]+?\.mp4[^"'\s\\<>]*"#)
    private static let iframe = re(#"<iframe[^>]+src=["']([^"']+)["']"#, [.caseInsensitive])
    private static let inf = re(#"#EXT-X-STREAM-INF:([^\r\n]*)"#)
    private static let res = re(#"RESOLUTION=(\d+)x(\d+)"#)
    private static let bwp = re(#"(?<![-A-Z])BANDWIDTH=(\d+)"#)
    private static let word = re(#"\b\w+\b"#)

    private static func groups(_ r: NSRegularExpression, _ s: String) -> [[String]] {
        let ns = s as NSString
        return r.matches(in: s, range: NSRange(location: 0, length: ns.length)).map { m in
            (0..<m.numberOfRanges).map { i in
                let g = m.range(at: i)
                return g.location == NSNotFound ? "" : ns.substring(with: g)
            }
        }
    }

    static func headers(_ r: Resolved) -> [String: String] {
        var h = ["User-Agent": r.ua.isEmpty ? Api.browserUA : r.ua]
        if let ref = r.referer, let u = URL(string: ref), let sc = u.scheme, let host = u.host {
            h["Referer"] = ref
            h["Origin"] = "\(sc)://\(host)"
        }
        return h
    }

    static func isDirect(_ u: String) -> Bool {
        let l = u.lowercased()
        return l.contains(".m3u8") || l.contains(".mp4") || l.contains(".mpd")
    }

    /// Reads the master playlist and lists its qualities, best first. Empty for a single-quality stream.
    static func variants(_ r: Resolved) async -> [Variant] {
        guard r.url.lowercased().contains(".m3u8"),
              let d = try? await Api.fetch(r.url, headers: headers(r)) else { return [] }
        let body = String(decoding: d, as: UTF8.self)
        var out: [Variant] = []
        for g in groups(inf, body) {
            guard let rs = groups(res, g[1]).first, let w = Int(rs[1]), let h = Int(rs[2]), h > 0 else { continue }
            let bw = Double(groups(bwp, g[1]).first?[1] ?? "") ?? 0
            if !out.contains(where: { $0.h == h }) { out.append(Variant(w: w, h: h, bw: bw)) }
        }
        return out.sorted { $0.h > $1.h }
    }

    static func resolve(_ url: String, ua: String) async throws -> Resolved? {
        var url = url
        if url.hasPrefix("//") { url = "https:" + url }
        if isDirect(url) { return Resolved(url: url, ua: ua.isEmpty ? Api.browserUA : ua, referer: nil) }
        return try await fromPage(url, parent: nil, depth: 0)
    }

    private static func fromPage(_ url: String, parent: String?, depth: Int) async throws -> Resolved? {
        guard let uri = URL(string: url), let sc = uri.scheme, let host = uri.host else { return nil }
        let origin = "\(sc)://\(host)/"
        let d = try await Api.fetch(url, headers: ["User-Agent": Api.browserUA, "Referer": parent ?? origin])
        let html = String(decoding: d, as: UTF8.self).replacingOccurrences(of: "\\/", with: "/")
        var text = html
        for g in groups(packed, html) {
            if let a = Int(g[2]) { text += "\n" + unpack(g[1], a, g[4].components(separatedBy: "|")) }
        }
        let all = text.replacingOccurrences(of: "\\/", with: "/")
        if let f = groups(m3u8, all).first { return Resolved(url: f[0], ua: Api.browserUA, referer: origin) }
        if let f = groups(mp4, all).first { return Resolved(url: f[0], ua: Api.browserUA, referer: origin) }
        if depth < 2 {
            for g in groups(iframe, html) {
                var src = g[1]
                if src.hasPrefix("//") { src = "https:" + src }
                else if src.hasPrefix("/") { src = "\(sc)://\(host)" + src }
                guard src.hasPrefix("http") else { continue }
                if let r = try? await fromPage(src, parent: url, depth: depth + 1) { return r }
            }
        }
        return nil
    }

    private static func unpack(_ p: String, _ a: Int, _ k: [String]) -> String {
        let ns = p as NSString
        var out = ""
        var last = 0
        for m in word.matches(in: p, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            let w = ns.substring(with: m.range)
            let i = unbase(w, a)
            out += (i >= 0 && i < k.count && !k[i].isEmpty) ? k[i] : w
            last = m.range.location + m.range.length
        }
        out += ns.substring(from: last)
        return out
    }

    private static let digits = Array("0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ")

    private static func unbase(_ s: String, _ a: Int) -> Int {
        var n = 0
        for ch in s {
            guard let v = digits.firstIndex(of: ch), v < a else { return -1 }
            n = n * a + v
            if n > Int(Int32.max) { return -1 }
        }
        return n
    }
}
