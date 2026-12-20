import Foundation
import CryptoKit

typealias J = [String: Any]

extension Dictionary where Key == String, Value == Any {
    func s(_ k: String) -> String {
        switch self[k] {
        case let v as String: return v
        case let v as NSNumber: return v.stringValue
        default: return ""
        }
    }
    func o(_ k: String) -> J? { self[k] as? J }
    func a(_ k: String) -> [J] { (self[k] as? [Any])?.compactMap { $0 as? J } ?? [] }
}

struct ApiError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

/// Network + one-week disk cache for API responses (same rules as the Android app).
enum Api {
    static let kr = "https://api.dfkz.site/krmzi/"
    static let mov = "https://wecima.bar/api.php"
    static let week: TimeInterval = 7 * 24 * 3600
    static let browserUA = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    static let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 20
        c.timeoutIntervalForResource = 40
        c.requestCachePolicy = .reloadIgnoringLocalCacheData
        c.urlCache = nil
        return URLSession(configuration: c)
    }()

    static func cacheDir(_ name: String) -> URL {
        let d = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent(name)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }
    static let dir = cacheDir("api")

    static func purgeOld() {
        DispatchQueue.global(qos: .background).async {
            let fm = FileManager.default
            for d in [cacheDir("api"), cacheDir("img")] {
                for f in (try? fm.contentsOfDirectory(at: d, includingPropertiesForKeys: [.contentModificationDateKey])) ?? [] {
                    if let m = try? f.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate,
                       Date().timeIntervalSince(m) > week { try? fm.removeItem(at: f) }
                }
            }
        }
    }

    static func enc(_ s: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return s.addingPercentEncoding(withAllowedCharacters: allowed) ?? s
    }

    static func url(_ s: String) -> URL? {
        if let u = URL(string: s) { return u }
        return URL(string: s.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")
    }

    static func md5(_ s: String) -> String {
        Insecure.MD5.hash(data: Data(s.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    static func fetch(_ urlString: String, headers: [String: String] = [:]) async throws -> Data {
        guard let u = url(urlString) else { throw ApiError(message: "رابط غير صالح") }
        var r = URLRequest(url: u)
        if urlString.contains("wecima.bar") {
            r.setValue("okhttp/4.12.0", forHTTPHeaderField: "User-Agent")
            r.setValue("sv_x9k2m7p4q8n3r6t1w5y0z", forHTTPHeaderField: "X-App-Key")
            r.setValue("0de08ec6cd0526dcc699041ed8e6dfb3", forHTTPHeaderField: "X-App-Sig")
            r.setValue("cebe2159", forHTTPHeaderField: "X-App-Chk")
            r.setValue("3b29c9ef4e872d8a", forHTTPHeaderField: "X-Device-ID")
            r.setValue("Samsung SM-S901B", forHTTPHeaderField: "X-Device-Name")
        } else {
            r.setValue(browserUA, forHTTPHeaderField: "User-Agent")
        }
        r.setValue("application/json, text/html, */*", forHTTPHeaderField: "Accept")
        for (k, v) in headers { r.setValue(v, forHTTPHeaderField: k) }
        let (d, resp) = try await session.data(for: r)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else { throw ApiError(message: "HTTP \(code)") }
        return d
    }

    /// Cached GET: served from disk for a week unless force is set. Falls back to the cache when offline.
    static func get(_ urlString: String, force: Bool) async throws -> Any {
        let f = dir.appendingPathComponent(md5(urlString))
        if !force,
           let m = try? f.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate,
           Date().timeIntervalSince(m) < week,
           let d = try? Data(contentsOf: f),
           let j = try? JSONSerialization.jsonObject(with: d, options: [.fragmentsAllowed]) {
            return j
        }
        do {
            let d = try await fetch(urlString)
            guard let j = try? JSONSerialization.jsonObject(with: d, options: [.fragmentsAllowed]) else {
                throw ApiError(message: "استجابة غير مفهومة من الخادم")
            }
            try? d.write(to: f)
            return j
        } catch {
            if let d = try? Data(contentsOf: f), let j = try? JSONSerialization.jsonObject(with: d, options: [.fragmentsAllowed]) { return j }
            throw error
        }
    }

    static func obj(_ urlString: String, force: Bool) async throws -> J {
        let o = try await get(urlString, force: force)
        if let d = o as? J { return d }
        if let a = o as? [Any] { return ["data": a] }
        throw ApiError(message: "استجابة غير مفهومة من الخادم")
    }
}
