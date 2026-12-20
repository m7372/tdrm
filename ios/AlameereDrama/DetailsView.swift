import SwiftUI

@MainActor
struct DetailsView: View {
    let item: Item
    @EnvironmentObject var router: Router
    @State private var title = ""
    @State private var cover = ""
    @State private var story = ""
    @State private var cast: [String] = []
    @State private var meta: [String] = []
    @State private var seasons: [Season] = []
    @State private var season = 0
    @State private var eps: [Ep] = []
    @State private var isFilm = false
    @State private var loading = true
    @State private var epsLoading = false
    @State private var error: String?
    @State private var refreshTick = 0

    private let epCols = [GridItem(.adaptive(minimum: 72), spacing: 10)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                header
                playButton.padding(.horizontal, 16)
                if !story.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        SectionTitle(title: "القصة")
                        Text(story).font(.subheadline).foregroundColor(Theme.sub).lineSpacing(4)
                    }
                    .padding(.horizontal, 16)
                }
                if !cast.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        SectionTitle(title: "بطولة")
                        Text(cast.joined(separator: " • ")).font(.subheadline).foregroundColor(Theme.sub)
                    }
                    .padding(.horizontal, 16)
                }
                if seasons.count > 1 { seasonPicker }
                if !isFilm { episodesGrid }
                if loading || epsLoading { ProgressView().tint(Theme.gold).frame(maxWidth: .infinity).padding(30) }
                if let error { ErrorBox(text: error) { Task { await load(force: true) } } }
            }
            .padding(.bottom, 30)
        }
        .background(Theme.bg.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await load(force: true) }
        .task { if title.isEmpty { title = Item.clean(item.title); await load(force: false) } }
        .onChange(of: router.play == nil) { closed in if closed { refreshTick += 1 } }
    }

    private var header: some View {
        ZStack(alignment: .bottom) {
            RemoteImage(url: cover.isEmpty ? item.image : cover, maxWidth: 900)
                .frame(maxWidth: .infinity).frame(height: 250).clipped()
                .blur(radius: cover.isEmpty ? 14 : 0)
                .overlay(LinearGradient(colors: [Theme.bg.opacity(0.2), Theme.bg], startPoint: .top, endPoint: .bottom))
            HStack(alignment: .bottom, spacing: 14) {
                RemoteImage(url: item.image)
                    .frame(width: 112, height: 168)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Theme.gold.opacity(0.5), lineWidth: 1))
                    .shadow(color: .black.opacity(0.6), radius: 10, y: 4)
                VStack(alignment: .leading, spacing: 8) {
                    Text(title).font(.system(size: 21, weight: .heavy)).foregroundColor(.white).lineLimit(3)
                    if !meta.isEmpty {
                        Text(meta.joined(separator: " • ")).font(.caption).foregroundColor(Theme.gold)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .offset(y: 50)
        }
        .padding(.bottom, 54)
    }

    private var playLabel: String {
        if isFilm { return "تشغيل" }
        _ = refreshTick
        if let i = resumeIndex { return "متابعة " + eps[i].label }
        return eps.isEmpty ? "تشغيل" : "تشغيل " + eps[0].label
    }

    private var resumeIndex: Int? {
        eps.firstIndex { UserDefaults.standard.double(forKey: "pos_" + $0.key) > 5 }
    }

    private var playButton: some View {
        Button { play(resumeIndex ?? 0) } label: {
            HStack(spacing: 8) {
                Image(systemName: "play.fill")
                Text(playLabel)
            }
            .font(.headline).foregroundColor(.white)
            .frame(maxWidth: .infinity).padding(.vertical, 14)
            .background(LinearGradient(colors: [Theme.crimson, Theme.crimson.opacity(0.75)], startPoint: .top, endPoint: .bottom))
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .shadow(color: Theme.crimson.opacity(0.45), radius: 10, y: 4)
        }
        .disabled(eps.isEmpty)
        .opacity(eps.isEmpty ? 0.5 : 1)
    }

    private var seasonPicker: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Array(seasons.enumerated()), id: \.element.slug) { i, s in
                    Button { Task { await selectSeason(i, force: false) } } label: {
                        Text(s.name).font(.subheadline.bold())
                            .foregroundColor(i == season ? .black : .white)
                            .padding(.horizontal, 14).padding(.vertical, 8)
                            .background(i == season ? Theme.gold : Theme.surface2)
                            .clipShape(Capsule())
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    private var episodesGrid: some View {
        VStack(alignment: .leading, spacing: 10) {
            if !eps.isEmpty { SectionTitle(title: "الحلقات (\(eps.count))") }
            LazyVGrid(columns: epCols, spacing: 10) {
                ForEach(Array(eps.enumerated()), id: \.element.id) { i, e in
                    Button { play(i) } label: {
                        VStack(spacing: 2) {
                            Text(e.n.isEmpty ? "\(i + 1)" : e.n).font(.system(size: 17, weight: .bold))
                            Text("حلقة").font(.system(size: 10)).foregroundColor(Theme.sub)
                        }
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity).padding(.vertical, 10)
                        .background(Theme.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(watched(e) ? Theme.gold : Color.white.opacity(0.06), lineWidth: watched(e) ? 1.5 : 1))
                    }
                }
            }
        }
        .padding(.horizontal, 16)
    }

    private func watched(_ e: Ep) -> Bool {
        _ = refreshTick
        return e.seen || UserDefaults.standard.double(forKey: "pos_" + e.key) > 5
    }

    private func play(_ i: Int) {
        guard i < eps.count else { return }
        router.play = PlayRequest(title: title, eps: eps, index: i)
    }

    private func load(force: Bool) async {
        loading = true
        error = nil
        if item.kind == .krSeries { await loadKr(force: force) } else { await loadMov(force: force) }
        loading = false
    }

    private func loadKr(force: Bool) async {
        do {
            let d = try await Api.obj(Api.kr + "series.php?id=" + Api.enc(item.key), force: force)
            cover = d.s("cover")
            story = d.s("story").replacingOccurrences(of: "\r", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
            cast = ((d["actors"] as? [Any]) ?? []).compactMap {
                ($0 as? String)?.replacingOccurrences(of: "،", with: "").trimmingCharacters(in: .whitespaces)
            }.filter { !$0.isEmpty }
            let c = d.s("episodes_count")
            meta = ["مسلسل تركي"] + (c.isEmpty ? [] : [c + " حلقة"])
            let list: [Ep] = d.a("episodes").enumerated().map { i, e in
                let n = e.s("episode_number")
                return Ep(src: .kr, key: e.s("id"), n: n.isEmpty ? String(i + 1) : n)
            }
            eps = list.sorted { num($0.n) < num($1.n) }
            if eps.isEmpty { error = "لا توجد حلقات متاحة حالياً" }
        } catch {
            self.error = "تعذر تحميل التفاصيل: " + error.localizedDescription
        }
    }

    private func loadMov(force: Bool) async {
        let raw = item.json
        let m = raw.o("meta")
        story = m?.s("story") ?? ""
        var tags: [String] = []
        if let terms = raw.o("terms") {
            for k in ["category", "genre", "release-year", "quality"] {
                if let n = terms.a(k).first?.s("name"), !n.isEmpty { tags.append(n) }
            }
        }
        if let r = m?.s("imdbRating"), !r.isEmpty { tags.append("IMDb " + r) }
        meta = tags
        if let n = raw.o("series_info")?.s("name"), !n.isEmpty { title = Item.clean(n) }
        var seriesSlug = raw.s("series_slug")
        if seriesSlug.isEmpty { seriesSlug = raw.s("serienameslug") }
        let seasonSlug = raw.s("season_slug")
        var list: [Season] = []
        if !seriesSlug.isEmpty { list = (try? await Sources.movSeasons(seriesSlug, force: force)) ?? [] }
        if list.isEmpty && !seasonSlug.isEmpty { list = [Season(slug: seasonSlug, name: "الحلقات")] }
        seasons = list
        if list.isEmpty {
            isFilm = true
            eps = [Ep(src: .mov, key: item.key)]
            return
        }
        let sel = list.firstIndex { $0.slug == seasonSlug } ?? (list.count - 1)
        await selectSeason(sel, force: force)
        if eps.isEmpty {
            // Season list came back empty: still let the user play this post.
            isFilm = true
            eps = [Ep(src: .mov, key: item.key, n: m?.s("number") ?? "")]
        }
    }

    private func selectSeason(_ i: Int, force: Bool) async {
        guard i < seasons.count else { return }
        season = i
        epsLoading = true
        eps = (try? await Sources.movSeasonEpisodes(seasons[i].slug, force: force)) ?? []
        epsLoading = false
    }
}
