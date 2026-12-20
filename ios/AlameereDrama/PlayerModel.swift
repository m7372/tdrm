import AVFoundation
import Combine
import UIKit

struct WebItem: Identifiable {
    let id = UUID()
    let url: URL
}

@MainActor
final class PlayerModel: ObservableObject {
    enum Fit: Int, CaseIterable { case fit, stretch, zoom }

    let player = AVPlayer()
    let title: String
    let eps: [Ep]
    @Published var index: Int
    @Published var servers: [Server] = []
    @Published var serverIndex = 0
    @Published var variants: [UUID: [Variant]] = [:]
    @Published var quality = 0            // 0 = automatic, otherwise max height
    @Published var speed: Float = 1
    @Published var fit: Fit = .fit
    @Published var loading = true
    @Published var status = "جاري تجهيز السيرفرات..."
    @Published var playing = false
    @Published var time: Double = 0
    @Published var duration: Double = 0
    @Published var realRes = ""
    @Published var bitrate = ""
    @Published var error: String?
    @Published var web: WebItem?
    @Published var nextIn: Int?

    private var resolved: [UUID: Resolved] = [:]
    private var timeObs: Any?
    private var endObs: NSObjectProtocol?
    private var statusObs: NSKeyValueObservation?
    private var loadTask: Task<Void, Never>?
    private var probeTask: Task<Void, Never>?
    private var nextTask: Task<Void, Never>?
    private var resumeAt: Double = 0
    private var lastSave = Date.distantPast

    init(req: PlayRequest) {
        title = req.title
        eps = req.eps
        index = min(max(req.index, 0), max(req.eps.count - 1, 0))
        player.automaticallyWaitsToMinimizeStalling = true
    }

    var ep: Ep { eps[index] }
    var fullTitle: String { ep.label.isEmpty ? title : title + " • " + ep.label }
    var hasNext: Bool { index + 1 < eps.count }
    var currentVariants: [Variant] { servers.indices.contains(serverIndex) ? variants[servers[serverIndex].id] ?? [] : [] }
    var currentServer: Server? { servers.indices.contains(serverIndex) ? servers[serverIndex] : nil }

    func start() {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        try? AVAudioSession.sharedInstance().setActive(true)
        timeObs = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }
        loadEpisode()
    }

    func stop() {
        savePosition(force: true)
        loadTask?.cancel(); probeTask?.cancel(); nextTask?.cancel()
        if let t = timeObs { player.removeTimeObserver(t); timeObs = nil }
        if let e = endObs { NotificationCenter.default.removeObserver(e); endObs = nil }
        statusObs = nil
        player.pause()
        player.replaceCurrentItem(with: nil)
    }

    // MARK: episodes

    func select(_ i: Int) {
        guard eps.indices.contains(i), i != index || error != nil else { return }
        savePosition(force: true)
        index = i
        loadEpisode()
    }

    func next() { if hasNext { select(index + 1) } }

    func cancelNext() { nextTask?.cancel(); nextIn = nil }

    private func loadEpisode() {
        loadTask?.cancel(); probeTask?.cancel(); cancelNext()
        player.pause()
        player.replaceCurrentItem(with: nil)
        servers = []; variants = [:]; resolved = [:]; serverIndex = 0
        time = 0; duration = 0; realRes = ""; bitrate = ""
        error = nil; loading = true; status = "جاري تجهيز السيرفرات..."
        resumeAt = UserDefaults.standard.double(forKey: "pos_" + ep.key)
        let e = ep
        loadTask = Task {
            do {
                let s = try await Sources.servers(e)
                if Task.isCancelled { return }
                guard !s.isEmpty else { fail("لا توجد سيرفرات تشغيل لهذه الحلقة"); return }
                servers = s
                await play(server: 0, tryNext: true)
                probeOthers()
            } catch {
                if !Task.isCancelled { fail("تعذر جلب السيرفرات: " + error.localizedDescription) }
            }
        }
    }

    private func fail(_ m: String) {
        loading = false
        error = m
    }

    func retry() { loadEpisode() }

    // MARK: servers

    private func resolve(_ s: Server) async -> Resolved? {
        if let r = resolved[s.id] { return r }
        guard let r = try? await Extractor.resolve(s.url, ua: s.ua) else { return nil }
        resolved[s.id] = r
        if variants[s.id] == nil { variants[s.id] = await Extractor.variants(r) }
        return r
    }

    /// Looks up the qualities of the other servers in the background so the menu can show them.
    private func probeOthers() {
        probeTask = Task {
            for s in servers.prefix(5) where resolved[s.id] == nil {
                if Task.isCancelled { return }
                _ = await resolve(s)
            }
        }
    }

    func switchServer(_ i: Int) {
        guard servers.indices.contains(i) else { return }
        resumeAt = time > 1 ? time : resumeAt
        loadTask?.cancel()
        loadTask = Task { await play(server: i, tryNext: false) }
    }

    private func play(server start: Int, tryNext: Bool) async {
        var i = start
        while i < servers.count {
            if Task.isCancelled { return }
            serverIndex = i
            loading = true
            error = nil
            status = "جاري الاتصال بـ " + servers[i].name + "..."
            if let r = await resolve(servers[i]) {
                if Task.isCancelled { return }
                attach(r)
                return
            }
            if !tryNext { break }
            i += 1
        }
        if Task.isCancelled { return }
        // No direct stream found: open the server's own page.
        let s = servers[min(start, servers.count - 1)]
        loading = false
        if let u = Api.url(s.url) {
            web = WebItem(url: u)
            status = ""
        } else {
            fail("تعذر تشغيل هذا السيرفر")
        }
    }

    private func attach(_ r: Resolved) {
        guard let u = Api.url(r.url) else { fail("رابط تشغيل غير صالح"); return }
        let asset = AVURLAsset(url: u, options: ["AVURLAssetHTTPHeaderFieldsKey": Extractor.headers(r)])
        let item = AVPlayerItem(asset: asset)
        item.preferredForwardBufferDuration = 20
        applyQuality(item)
        statusObs = item.observe(\.status, options: [.new]) { [weak self] it, _ in
            let st = it.status
            let msg = it.error?.localizedDescription
            Task { @MainActor in self?.itemStatus(st, msg) }
        }
        if let e = endObs { NotificationCenter.default.removeObserver(e) }
        endObs = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.ended() }
        }
        player.replaceCurrentItem(with: item)
        player.playImmediately(atRate: speed)
    }

    private func itemStatus(_ st: AVPlayerItem.Status, _ msg: String?) {
        switch st {
        case .readyToPlay:
            status = ""
            if resumeAt > 5 {
                player.seek(to: CMTime(seconds: resumeAt, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
                resumeAt = 0
            }
        case .failed:
            if serverIndex + 1 < servers.count {
                let n = serverIndex + 1
                loadTask?.cancel()
                loadTask = Task { await play(server: n, tryNext: true) }
            } else {
                fail("تعذر تشغيل الفيديو" + (msg.map { ": " + $0 } ?? ""))
            }
        default: break
        }
    }

    // MARK: quality / speed / fit

    func setQuality(_ h: Int) {
        quality = h
        UserDefaults.standard.set(h, forKey: "quality")
        if let item = player.currentItem { applyQuality(item) }
    }

    private func applyQuality(_ item: AVPlayerItem) {
        if quality == 0 {
            item.preferredPeakBitRate = 0
            item.preferredMaximumResolution = .zero
            return
        }
        let v = currentVariants.first { $0.h == quality } ?? currentVariants.first { $0.h <= quality }
        item.preferredMaximumResolution = CGSize(width: CGFloat(v?.w ?? 4096), height: CGFloat(v?.h ?? quality))
        item.preferredPeakBitRate = (v?.bw ?? 0) > 0 ? v!.bw * 1.1 : 0
    }

    func setSpeed(_ s: Float) {
        speed = s
        if player.rate != 0 { player.rate = s }
    }

    func cycleFit() {
        fit = Fit(rawValue: (fit.rawValue + 1) % Fit.allCases.count) ?? .fit
    }

    // MARK: transport

    func togglePlay() {
        if player.timeControlStatus == .paused { player.playImmediately(atRate: speed) } else { player.pause() }
        tick()
    }

    func seek(by d: Double) { seek(to: max(0, min(time + d, duration > 0 ? duration - 1 : time + d))) }

    func seek(to t: Double) {
        time = t
        player.seek(to: CMTime(seconds: t, preferredTimescale: 600))
    }

    private func tick() {
        guard let item = player.currentItem else { playing = false; return }
        let t = player.currentTime().seconds
        if t.isFinite { time = t }
        let d = item.duration.seconds
        if d.isFinite && d > 0 { duration = d }
        playing = player.timeControlStatus == .playing
        let waiting = player.timeControlStatus == .waitingToPlayAtSpecifiedRate
        if error == nil { loading = waiting || item.status == .unknown }
        let size = item.presentationSize
        if size.height > 0 { realRes = "\(Int(size.height))p" }
        if let ev = item.accessLog()?.events.last, ev.indicatedBitrate > 0 {
            bitrate = String(format: "%.1f Mbps", ev.indicatedBitrate / 1_000_000)
        }
        if playing { savePosition(force: false) }
    }

    private func savePosition(force: Bool) {
        guard !eps.isEmpty, time > 5 else { return }
        guard force || Date().timeIntervalSince(lastSave) > 5 else { return }
        lastSave = Date()
        let k = ep.key
        if duration > 0 && time > duration * 0.95 {
            UserDefaults.standard.removeObject(forKey: "pos_" + k)
            UserDefaults.standard.set(true, forKey: "seen_" + k)
        } else {
            UserDefaults.standard.set(time, forKey: "pos_" + k)
        }
    }

    private func ended() {
        UserDefaults.standard.removeObject(forKey: "pos_" + ep.key)
        UserDefaults.standard.set(true, forKey: "seen_" + ep.key)
        playing = false
        guard hasNext else { return }
        nextTask?.cancel()
        nextTask = Task {
            for s in stride(from: 5, to: 0, by: -1) {
                nextIn = s
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                if Task.isCancelled { return }
            }
            nextIn = nil
            next()
        }
    }

    func restoreQuality() { quality = UserDefaults.standard.integer(forKey: "quality") }
}
