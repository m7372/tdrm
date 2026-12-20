import SwiftUI
import AVKit
import WebKit

final class PlayerUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}

struct PlayerLayerView: UIViewRepresentable {
    let player: AVPlayer
    let fit: PlayerModel.Fit

    func makeUIView(context: Context) -> PlayerUIView {
        let v = PlayerUIView()
        v.backgroundColor = .black
        v.playerLayer.player = player
        return v
    }

    func updateUIView(_ v: PlayerUIView, context: Context) {
        switch fit {
        case .fit: v.playerLayer.videoGravity = .resizeAspect
        case .stretch: v.playerLayer.videoGravity = .resize
        case .zoom: v.playerLayer.videoGravity = .resizeAspectFill
        }
    }
}

struct AirPlayButton: UIViewRepresentable {
    func makeUIView(context: Context) -> AVRoutePickerView {
        let v = AVRoutePickerView()
        v.tintColor = .white
        v.activeTintColor = UIColor(red: 0.93, green: 0.74, blue: 0.38, alpha: 1)
        return v
    }
    func updateUIView(_ uiView: AVRoutePickerView, context: Context) {}
}

struct WebPlayer: UIViewRepresentable {
    let url: URL
    func makeUIView(context: Context) -> WKWebView {
        let c = WKWebViewConfiguration()
        c.allowsInlineMediaPlayback = true
        c.mediaTypesRequiringUserActionForPlayback = []
        let w = WKWebView(frame: .zero, configuration: c)
        w.isOpaque = false
        w.backgroundColor = .black
        w.scrollView.backgroundColor = .black
        w.load(URLRequest(url: url))
        return w
    }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

enum Orientation {
    static func set(landscape: Bool) {
        guard UIDevice.current.userInterfaceIdiom == .phone else { return }
        if #available(iOS 16.0, *) {
            guard let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first else { return }
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: landscape ? .landscape : .portrait)) { _ in }
        } else {
            let o: UIInterfaceOrientation = landscape ? .landscapeRight : .portrait
            UIDevice.current.setValue(o.rawValue, forKey: "orientation")
            UIViewController.attemptRotationToDeviceOrientation()
        }
    }
}

@MainActor
struct PlayerView: View {
    @StateObject private var m: PlayerModel
    @Environment(\.dismiss) private var dismiss
    @State private var controls = true
    @State private var hideToken = 0
    @State private var scrub: Double?
    @State private var showEpisodes = false
    @State private var watermark = 0.4
    @State private var flash: String?
    @State private var flashToken = 0

    init(req: PlayRequest) {
        _m = StateObject(wrappedValue: PlayerModel(req: req))
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            PlayerLayerView(player: m.player, fit: m.fit).ignoresSafeArea()

            // Tap: show/hide controls. Double tap on a side: jump 10 seconds.
            HStack(spacing: 0) {
                tapZone(-10)
                tapZone(10)
            }
            .environment(\.layoutDirection, .leftToRight)
            .ignoresSafeArea()

            if m.loading && m.error == nil {
                VStack(spacing: 12) {
                    ProgressView().tint(Theme.gold).scaleEffect(1.7)
                    if !m.status.isEmpty { Text(m.status).font(.footnote).foregroundColor(.white.opacity(0.8)) }
                }
                .allowsHitTesting(false)
            }

            if let f = flash {
                Text(f).font(.system(size: 22, weight: .bold)).foregroundColor(.white)
                    .padding(.horizontal, 18).padding(.vertical, 10)
                    .background(.black.opacity(0.55)).clipShape(Capsule())
                    .allowsHitTesting(false)
            }

            // Logo watermark: faint in the bottom-right corner, fades away once the video plays.
            VStack {
                Spacer()
                HStack {
                    Spacer()
                    Image("Logo").resizable().scaledToFit().frame(width: 54, height: 54)
                        .opacity(watermark)
                        .padding(.trailing, 22).padding(.bottom, controls ? 86 : 20)
                }
            }
            .environment(\.layoutDirection, .leftToRight)
            .allowsHitTesting(false)

            if controls { controlsLayer.transition(.opacity) }

            if let e = m.error { errorLayer(e) }

            if let n = m.nextIn { nextLayer(n) }
        }
        .statusBarHidden(true)
        .persistentSystemOverlaysHiddenIfAvailable()
        .onAppear {
            m.restoreQuality()
            m.start()
            Orientation.set(landscape: true)
            UIApplication.shared.isIdleTimerDisabled = true
            scheduleHide()
        }
        .onDisappear {
            m.stop()
            Orientation.set(landscape: false)
            UIApplication.shared.isIdleTimerDisabled = false
        }
        .onChange(of: m.playing) { p in
            if p {
                withAnimation(.easeOut(duration: 1.4).delay(2.5)) { watermark = 0 }
                scheduleHide()
            } else {
                withAnimation(.easeIn(duration: 0.3)) { watermark = 0.4 }
            }
        }
        .sheet(isPresented: $showEpisodes) { episodesSheet }
        .fullScreenCover(item: $m.web) { w in
            ZStack(alignment: .topLeading) {
                Color.black.ignoresSafeArea()
                WebPlayer(url: w.url).ignoresSafeArea()
                Button { m.web = nil } label: {
                    Image(systemName: "xmark").font(.headline).foregroundColor(.white)
                        .frame(width: 40, height: 40).background(.black.opacity(0.6)).clipShape(Circle())
                }
                .padding(16)
            }
            .environment(\.layoutDirection, .leftToRight)
            .statusBarHidden(true)
        }
    }

    // MARK: layers

    private func tapZone(_ seconds: Double) -> some View {
        Color.clear
            .contentShape(Rectangle())
            .onTapGesture(count: 2) {
                m.seek(by: seconds)
                showFlash(seconds > 0 ? "+10 ث ⏩" : "⏪ -10 ث")
            }
            .onTapGesture {
                withAnimation(.easeInOut(duration: 0.2)) { controls.toggle() }
                if controls { scheduleHide() }
            }
    }

    private var controlsLayer: some View {
        ZStack {
            VStack {
                LinearGradient(colors: [.black.opacity(0.75), .clear], startPoint: .top, endPoint: .bottom).frame(height: 120)
                Spacer()
                LinearGradient(colors: [.clear, .black.opacity(0.8)], startPoint: .top, endPoint: .bottom).frame(height: 140)
            }
            .ignoresSafeArea()
            .allowsHitTesting(false)

            VStack(spacing: 0) {
                topBar
                Spacer()
                centerButtons
                Spacer()
                bottomBar
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 10)
        }
    }

    private var topBar: some View {
        HStack(spacing: 14) {
            iconButton("xmark") { dismiss() }
            VStack(alignment: .leading, spacing: 3) {
                Text(m.fullTitle).font(.system(size: 16, weight: .bold)).foregroundColor(.white).lineLimit(1)
                HStack(spacing: 6) {
                    if let s = m.currentServer { Text(s.name) }
                    if !m.realRes.isEmpty { chip(m.realRes, Theme.gold, .black) }
                    if !m.bitrate.isEmpty { Text(m.bitrate) }
                }
                .font(.caption2).foregroundColor(.white.opacity(0.75))
            }
            Spacer(minLength: 8)
            if m.eps.count > 1 { iconButton("list.bullet.rectangle") { showEpisodes = true } }
            serversMenu
            qualityMenu
            speedMenu
            iconButton(fitIcon) {
                m.cycleFit()
                showFlash(["ملاءمة", "تمديد", "تكبير"][m.fit.rawValue])
            }
            AirPlayButton().frame(width: 30, height: 30)
        }
    }

    private var fitIcon: String {
        switch m.fit {
        case .fit: return "rectangle.arrowtriangle.2.inward"
        case .stretch: return "arrow.left.and.right.square"
        case .zoom: return "arrow.up.left.and.arrow.down.right"
        }
    }

    private var centerButtons: some View {
        HStack(spacing: 54) {
            Button { m.seek(by: -10); scheduleHide() } label: {
                Image(systemName: "gobackward.10").font(.system(size: 30, weight: .semibold))
            }
            Button { m.togglePlay(); scheduleHide() } label: {
                Image(systemName: m.playing ? "pause.fill" : "play.fill")
                    .font(.system(size: 34, weight: .bold))
                    .frame(width: 76, height: 76)
                    .background(Theme.crimson.opacity(0.9)).clipShape(Circle())
                    .shadow(color: Theme.crimson.opacity(0.5), radius: 12)
            }
            Button { m.seek(by: 10); scheduleHide() } label: {
                Image(systemName: "goforward.10").font(.system(size: 30, weight: .semibold))
            }
        }
        .foregroundColor(.white)
        .environment(\.layoutDirection, .leftToRight)
    }

    private var bottomBar: some View {
        VStack(spacing: 6) {
            Slider(value: Binding(get: { scrub ?? m.time }, set: { scrub = $0; hideToken += 1 }),
                   in: 0...max(m.duration, 1),
                   onEditingChanged: { editing in
                       if !editing, let s = scrub { m.seek(to: s); scrub = nil; scheduleHide() }
                   })
                .tint(Theme.crimson)
            HStack {
                Text(fmt(scrub ?? m.time))
                Spacer()
                if m.hasNext {
                    Button { m.next() } label: {
                        HStack(spacing: 4) { Image(systemName: "forward.end.fill"); Text("التالية") }
                            .font(.caption.bold()).foregroundColor(.white)
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .background(.white.opacity(0.15)).clipShape(Capsule())
                    }
                    .environment(\.layoutDirection, .rightToLeft)
                    Spacer()
                }
                Text(m.duration > 0 ? fmt(m.duration) : "--:--")
            }
            .font(.caption.monospacedDigit()).foregroundColor(.white.opacity(0.85))
        }
        .environment(\.layoutDirection, .leftToRight)
    }

    private var qualityMenu: some View {
        Menu {
            Button { m.setQuality(0); showFlash("تلقائي") } label: { checkLabel("تلقائي (حسب سرعة الإنترنت)", m.quality == 0) }
            let vs = m.currentVariants
            if vs.isEmpty {
                Text("هذا السيرفر يعطي جودة واحدة" + (m.realRes.isEmpty ? "" : " (" + m.realRes + ")"))
            } else {
                ForEach(vs, id: \.h) { v in
                    Button { m.setQuality(v.h); showFlash(qLabel(v.h)) } label: { checkLabel(qLabel(v.h), m.quality == v.h) }
                }
            }
        } label: { menuIcon("sparkles.tv") }
    }

    private var serversMenu: some View {
        Menu {
            ForEach(Array(m.servers.enumerated()), id: \.element.id) { i, s in
                Button { m.switchServer(i) } label: {
                    let best = m.variants[s.id]?.first.map { " • " + qLabel($0.h) } ?? ""
                    checkLabel(s.name + best, i == m.serverIndex)
                }
            }
        } label: { menuIcon("server.rack") }
        .disabled(m.servers.count < 2)
        .opacity(m.servers.count < 2 ? 0.45 : 1)
    }

    private var speedMenu: some View {
        Menu {
            ForEach([0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0], id: \.self) { s in
                Button { m.setSpeed(Float(s)); showFlash(speedText(Float(s))) } label: {
                    checkLabel(speedText(Float(s)), abs(m.speed - Float(s)) < 0.01)
                }
            }
        } label: { menuIcon("speedometer") }
    }

    private var episodesSheet: some View {
        NavigationView {
            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 70), spacing: 10)], spacing: 10) {
                    ForEach(Array(m.eps.enumerated()), id: \.element.id) { i, e in
                        Button {
                            showEpisodes = false
                            m.select(i)
                        } label: {
                            Text(e.n.isEmpty ? "\(i + 1)" : e.n).font(.system(size: 17, weight: .bold))
                                .foregroundColor(i == m.index ? .black : .white)
                                .frame(maxWidth: .infinity).padding(.vertical, 13)
                                .background(i == m.index ? Theme.gold : Theme.surface2)
                                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                    }
                }
                .padding(16)
            }
            .background(Theme.bg.ignoresSafeArea())
            .navigationTitle(m.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("إغلاق") { showEpisodes = false } }
            }
        }
        .environment(\.layoutDirection, .rightToLeft)
        .preferredColorScheme(.dark)
    }

    private func errorLayer(_ e: String) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle.fill").font(.system(size: 36)).foregroundColor(Theme.gold)
            Text(e).font(.subheadline).foregroundColor(.white).multilineTextAlignment(.center)
            HStack(spacing: 12) {
                Button("إعادة المحاولة") { m.retry() }
                    .padding(.horizontal, 18).padding(.vertical, 9).background(Theme.crimson).clipShape(Capsule())
                if m.servers.count > 1 {
                    Button("سيرفر آخر") { m.switchServer((m.serverIndex + 1) % m.servers.count) }
                        .padding(.horizontal, 18).padding(.vertical, 9).background(.white.opacity(0.15)).clipShape(Capsule())
                }
                Button("إغلاق") { dismiss() }
                    .padding(.horizontal, 18).padding(.vertical, 9).background(.white.opacity(0.15)).clipShape(Capsule())
            }
            .font(.subheadline.bold()).foregroundColor(.white)
        }
        .padding(26)
        .background(.black.opacity(0.8))
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        .padding(30)
    }

    private func nextLayer(_ n: Int) -> some View {
        VStack {
            Spacer()
            HStack(spacing: 12) {
                Text("الحلقة التالية خلال \(n)…").font(.subheadline.bold())
                Button("شغّل الآن") { m.cancelNext(); m.next() }.foregroundColor(Theme.gold)
                Button("إلغاء") { m.cancelNext() }.foregroundColor(.white.opacity(0.7))
            }
            .foregroundColor(.white)
            .padding(.horizontal, 18).padding(.vertical, 12)
            .background(.black.opacity(0.8)).clipShape(Capsule())
            .padding(.bottom, 40)
        }
    }

    // MARK: helpers

    private func iconButton(_ name: String, _ action: @escaping () -> Void) -> some View {
        Button { action(); scheduleHide() } label: { menuIcon(name) }
    }

    private func menuIcon(_ name: String) -> some View {
        Image(systemName: name).font(.system(size: 17, weight: .semibold)).foregroundColor(.white)
            .frame(width: 38, height: 38).background(.white.opacity(0.12)).clipShape(Circle())
    }

    @ViewBuilder
    private func checkLabel(_ t: String, _ on: Bool) -> some View {
        if on { Label(t, systemImage: "checkmark") } else { Text(t) }
    }

    private func chip(_ t: String, _ bg: Color, _ fg: Color) -> some View {
        Text(t).font(.system(size: 10, weight: .heavy)).foregroundColor(fg)
            .padding(.horizontal, 5).padding(.vertical, 1).background(bg).clipShape(Capsule())
    }

    private func qLabel(_ h: Int) -> String {
        switch h {
        case 2160...: return "\(h)p 4K"
        case 1080..<2160: return "\(h)p Full HD"
        case 720..<1080: return "\(h)p HD"
        default: return "\(h)p"
        }
    }

    private func speedText(_ s: Float) -> String { s == 1 ? "عادية" : String(format: "%gx", s) }

    private func fmt(_ t: Double) -> String {
        guard t.isFinite, t >= 0 else { return "0:00" }
        let s = Int(t)
        return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String(format: "%d:%02d", s / 60, s % 60)
    }

    private func scheduleHide() {
        hideToken += 1
        let t = hideToken
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 4_000_000_000)
            if t == hideToken && m.playing && scrub == nil {
                withAnimation(.easeInOut(duration: 0.3)) { controls = false }
            }
        }
    }

    private func showFlash(_ s: String) {
        flash = s
        flashToken += 1
        let t = flashToken
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 900_000_000)
            if t == flashToken { withAnimation { flash = nil } }
        }
    }
}

extension View {
    @ViewBuilder
    func persistentSystemOverlaysHiddenIfAvailable() -> some View {
        if #available(iOS 16.0, *) { self.persistentSystemOverlays(.hidden) } else { self }
    }
}
