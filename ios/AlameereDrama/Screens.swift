import Combine
import SwiftUI

struct HomeRow: Identifiable {
    let id: String
    let feed: Feed
    var items: [Item]
}

@MainActor
struct HomeView: View {
    @State private var rows: [HomeRow] = []
    @State private var hero: [Item] = []
    @State private var loading = false
    @State private var error: String?

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 24) {
                if !hero.isEmpty { HeroCarousel(items: hero) }
                ForEach(rows) { RowView(row: $0) }
                if loading && rows.isEmpty {
                    ProgressView().tint(Theme.gold).scaleEffect(1.4).frame(maxWidth: .infinity).padding(80)
                }
                if let error, rows.isEmpty {
                    ErrorBox(text: error) { Task { await load(force: true) } }
                }
            }
            .padding(.bottom, 24)
        }
        .background(Theme.bg.ignoresSafeArea())
        .navigationTitle("الأميري دراما")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button { Task { await load(force: true) } } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "arrow.clockwise")
                        Text("المضاف حديثاً").font(.footnote.bold())
                    }
                }
                .disabled(loading)
            }
        }
        .refreshable { await load(force: true) }
        .task { if rows.isEmpty { await load(force: false) } }
    }

    private func load(force: Bool) async {
        loading = true
        error = nil
        let defs: [(String, Feed)] = [("آخر الحلقات التركية", .krLatest), ("أحدث الأفلام والمسلسلات", .movLatest),
                                      ("المسلسلات التركية", .krSeries)] + Feed.homeCats.map { ($0, Feed.movCat($0)) }
        var res: [Int: [Item]] = [:]
        var lastError: String?
        await withTaskGroup(of: (Int, [Item]?, String?).self) { g in
            for (i, d) in defs.enumerated() {
                let feed = d.1
                g.addTask {
                    do { return (i, try await feed.load(page: 1, force: force), nil) }
                    catch { return (i, nil, error.localizedDescription) }
                }
            }
            for await r in g {
                if let it = r.1 { res[r.0] = it }
                if let e = r.2 { lastError = e }
            }
        }
        let built: [HomeRow] = defs.enumerated().compactMap { i, d in
            guard let it = res[i], !it.isEmpty else { return nil }
            return HomeRow(id: d.0, feed: d.1, items: Array(it.prefix(20)))
        }
        if !built.isEmpty || rows.isEmpty { rows = built }
        let h = Array((res[1] ?? res[0] ?? []).prefix(7))
        if !h.isEmpty { hero = h }
        if rows.isEmpty { error = lastError ?? "لا يوجد محتوى حالياً" }
        loading = false
    }
}

struct HeroCarousel: View {
    let items: [Item]
    @State private var page = 0
    private let timer = Timer.publish(every: 5, on: .main, in: .common).autoconnect()

    var body: some View {
        TabView(selection: $page) {
            ForEach(Array(items.enumerated()), id: \.element.id) { i, it in
                ItemLink(item: it) {
                    ZStack(alignment: .bottomLeading) {
                        RemoteImage(url: it.image, maxWidth: 900)
                            .frame(maxWidth: .infinity, maxHeight: .infinity).clipped()
                        LinearGradient(colors: [.clear, Theme.bg.opacity(0.65), Theme.bg], startPoint: .top, endPoint: .bottom)
                        VStack(alignment: .leading, spacing: 8) {
                            Text(Item.clean(it.title)).font(.system(size: 22, weight: .heavy)).foregroundColor(.white).lineLimit(2)
                            HStack(spacing: 8) {
                                if !it.ribbon.isEmpty { tag(it.ribbon, Theme.gold, .black) }
                                if !it.badge.isEmpty { tag(it.badge, Theme.crimson, .white) }
                                HStack(spacing: 4) { Image(systemName: "play.fill"); Text("شاهد الآن") }
                                    .font(.caption.bold()).foregroundColor(.white)
                                    .padding(.horizontal, 10).padding(.vertical, 5)
                                    .background(Color.white.opacity(0.16)).clipShape(Capsule())
                            }
                        }
                        .padding(.horizontal, 18).padding(.bottom, 34)
                    }
                }
                .tag(i)
            }
        }
        .tabViewStyle(.page(indexDisplayMode: .always))
        .frame(height: 270)
        .onReceive(timer) { _ in
            guard items.count > 1 else { return }
            withAnimation(.easeInOut(duration: 0.6)) { page = (page + 1) % items.count }
        }
    }

    private func tag(_ t: String, _ bg: Color, _ fg: Color) -> some View {
        Text(t).font(.caption.bold()).foregroundColor(fg).padding(.horizontal, 8).padding(.vertical, 4)
            .background(bg).clipShape(Capsule())
    }
}

struct RowView: View {
    let row: HomeRow

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionTitle(title: row.id)
                Spacer()
                NavigationLink(destination: GridScreen(title: row.id, feed: row.feed)) {
                    HStack(spacing: 2) { Text("عرض الكل"); Image(systemName: "chevron.left") }
                        .font(.subheadline.weight(.semibold)).foregroundColor(Theme.gold)
                }
            }
            .padding(.horizontal, 16)
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(alignment: .top, spacing: 12) {
                    ForEach(row.items) { it in
                        ItemLink(item: it) { PosterCard(item: it) }.frame(width: 116)
                    }
                }
                .padding(.horizontal, 16)
            }
        }
    }
}

@MainActor
struct GridScreen: View {
    let title: String
    let feed: Feed
    @State private var items: [Item] = []
    @State private var page = 0
    @State private var end = false
    @State private var loading = false
    @State private var error: String?
    private let cols = [GridItem(.adaptive(minimum: 104, maximum: 170), spacing: 12)]

    var body: some View {
        ScrollView {
            LazyVGrid(columns: cols, spacing: 16) {
                ForEach(items) { it in
                    ItemLink(item: it) { PosterCard(item: it) }
                        .onAppear { if it.id == items.last?.id { Task { await more(force: false) } } }
                }
            }
            .padding(16)
            if loading { ProgressView().tint(Theme.gold).padding(30) }
            if let error { ErrorBox(text: error) { Task { await reload(force: true) } } }
            if !loading && error == nil && end && items.isEmpty {
                Text("لا توجد نتائج").foregroundColor(Theme.sub).padding(60)
            }
        }
        .background(Theme.bg.ignoresSafeArea())
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await reload(force: true) }
        .task { if items.isEmpty && !end { await reload(force: false) } }
    }

    private func reload(force: Bool) async {
        items = []; page = 0; end = false; error = nil
        await more(force: force)
    }

    private func more(force: Bool) async {
        guard !loading, !end else { return }
        loading = true
        do {
            let n = try await feed.load(page: page + 1, force: force)
            page += 1
            let ids = Set(items.map(\.id))
            let fresh = n.filter { !ids.contains($0.id) }
            items += fresh
            if fresh.isEmpty || !feed.paged { end = true }
        } catch {
            if items.isEmpty { self.error = error.localizedDescription }
            end = true
        }
        loading = false
    }
}

@MainActor
struct CategoriesView: View {
    @State private var cats: [String] = []
    private let cols = [GridItem(.adaptive(minimum: 150), spacing: 12)]

    var body: some View {
        ScrollView {
            LazyVGrid(columns: cols, spacing: 12) {
                tile("آخر الحلقات التركية", "sparkles.tv", .krLatest)
                tile("أحدث الأفلام والمسلسلات", "film.stack", .movLatest)
                ForEach(cats, id: \.self) { c in tile(c, icon(c), .movCat(c)) }
            }
            .padding(16)
        }
        .background(Theme.bg.ignoresSafeArea())
        .navigationTitle("الأقسام")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
    }

    private func icon(_ c: String) -> String {
        if c.contains("انمي") { return "sparkles" }
        if c.contains("افلام") { return "film" }
        return "tv"
    }

    private func tile(_ t: String, _ icon: String, _ f: Feed) -> some View {
        NavigationLink(destination: GridScreen(title: t, feed: f)) {
            HStack(spacing: 10) {
                Image(systemName: icon).font(.title3).foregroundColor(Theme.gold).frame(width: 28)
                Text(t).font(.subheadline.bold()).foregroundColor(.white).lineLimit(2).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14).frame(height: 64)
            .background(LinearGradient(colors: [Theme.surface2, Theme.surface], startPoint: .topLeading, endPoint: .bottomTrailing))
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(Theme.gold.opacity(0.18)))
        }
        .buttonStyle(.plain)
    }

    private func load() async {
        guard cats.isEmpty else { return }
        var names: [String] = []
        if let o = try? await Api.get(Api.mov + "?action=categories", force: false) {
            let arr = (o as? [Any]) ?? ((o as? J)?["data"] as? [Any]) ?? []
            names = arr.compactMap { ($0 as? J)?.s("name") }.filter { !$0.isEmpty }
        }
        cats = names.isEmpty ? Feed.homeCats : names
    }
}

struct SearchView: View {
    @State private var text = ""
    @State private var query = ""

    var body: some View {
        Group {
            if query.isEmpty {
                VStack(spacing: 14) {
                    Image(systemName: "magnifyingglass").font(.system(size: 46))
                    Text("ابحث عن مسلسل أو فيلم").font(.headline)
                }
                .foregroundColor(Theme.sub)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Theme.bg.ignoresSafeArea())
                .navigationTitle("البحث")
                .navigationBarTitleDisplayMode(.inline)
            } else {
                GridScreen(title: "نتائج: " + query, feed: .search(query)).id(query)
            }
        }
        .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "اسم المسلسل أو الفيلم")
        .onSubmit(of: .search) { query = text.trimmingCharacters(in: .whitespacesAndNewlines) }
    }
}
