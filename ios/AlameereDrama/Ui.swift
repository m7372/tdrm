import SwiftUI
import UIKit

enum Theme {
    static let bg = Color(red: 0.035, green: 0.043, blue: 0.063)
    static let surface = Color(red: 0.085, green: 0.095, blue: 0.125)
    static let surface2 = Color(red: 0.13, green: 0.14, blue: 0.18)
    static let crimson = Color(red: 0.77, green: 0.08, blue: 0.18)
    static let gold = Color(red: 0.93, green: 0.74, blue: 0.38)
    static let sub = Color.white.opacity(0.62)
    static let uiBg = UIColor(red: 0.035, green: 0.043, blue: 0.063, alpha: 1)
}

final class Router: ObservableObject {
    @Published var play: PlayRequest?
}

/// Poster images: memory + one-week disk cache, decoded at thumbnail size to save memory.
final class ImageStore {
    static let shared = ImageStore()
    private let mem = NSCache<NSString, UIImage>()
    private let dir = Api.cacheDir("img")

    init() { mem.countLimit = 250 }

    func image(_ url: String, maxWidth: CGFloat = 420) async -> UIImage? {
        guard !url.isEmpty else { return nil }
        let k = url as NSString
        if let i = mem.object(forKey: k) { return i }
        let f = dir.appendingPathComponent(Api.md5(url))
        var data = try? Data(contentsOf: f)
        if data == nil {
            data = try? await Api.fetch(url)
            if let d = data { try? d.write(to: f) }
        }
        guard let d = data, let raw = UIImage(data: d) else { return nil }
        var img = raw
        if raw.size.width > maxWidth, raw.size.width > 0 {
            let size = CGSize(width: maxWidth, height: maxWidth * raw.size.height / raw.size.width)
            img = await raw.byPreparingThumbnail(ofSize: size) ?? raw
        }
        mem.setObject(img, forKey: k)
        return img
    }
}

struct RemoteImage: View {
    let url: String
    var maxWidth: CGFloat = 420
    @State private var img: UIImage?

    var body: some View {
        ZStack {
            Theme.surface
            if let img {
                Image(uiImage: img).resizable().scaledToFill()
            } else {
                Image(systemName: "film").font(.title2).foregroundColor(Theme.sub.opacity(0.5))
            }
        }
        .task(id: url) { img = await ImageStore.shared.image(url, maxWidth: maxWidth) }
    }
}

struct PosterCard: View {
    let item: Item

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Color.clear
                .aspectRatio(2.0 / 3.0, contentMode: .fit)
                .overlay(RemoteImage(url: item.image))
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .overlay(alignment: .topLeading) {
                    if !item.badge.isEmpty {
                        Text(item.badge).font(.system(size: 10, weight: .bold)).foregroundColor(.white)
                            .padding(.horizontal, 6).padding(.vertical, 3)
                            .background(Theme.crimson).clipShape(Capsule()).padding(6)
                    }
                }
                .overlay(alignment: .bottom) {
                    if !item.ribbon.isEmpty {
                        Text(item.ribbon).font(.system(size: 10, weight: .bold)).foregroundColor(.black)
                            .lineLimit(1).frame(maxWidth: .infinity).padding(.vertical, 4)
                            .background(Theme.gold)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .padding(4)
                    }
                }
                .shadow(color: .black.opacity(0.5), radius: 6, y: 3)
            Text(Item.clean(item.title))
                .font(.system(size: 12.5, weight: .semibold)).foregroundColor(.white)
                .lineLimit(2).multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, minHeight: 32, alignment: .topLeading)
        }
    }
}

/// Opens an item: episodes play straight away, series and films open their page.
struct ItemLink<Label: View>: View {
    let item: Item
    @ViewBuilder let label: () -> Label
    @EnvironmentObject var router: Router

    var body: some View {
        if item.kind == .krEpisode {
            Button {
                router.play = PlayRequest(title: Item.clean(item.title), eps: [Ep(src: .kr, key: item.key, n: num(item.badge) > 0 ? String(num(item.badge)) : "")], index: 0)
            } label: { label() }
            .buttonStyle(.plain)
        } else {
            NavigationLink(destination: DetailsView(item: item)) { label() }
                .buttonStyle(.plain)
        }
    }
}

struct ErrorBox: View {
    let text: String
    let retry: () -> Void

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "wifi.exclamationmark").font(.system(size: 34)).foregroundColor(Theme.gold)
            Text(text).font(.subheadline).foregroundColor(Theme.sub).multilineTextAlignment(.center)
            Button("إعادة المحاولة", action: retry)
                .font(.headline).foregroundColor(.white)
                .padding(.horizontal, 22).padding(.vertical, 10)
                .background(Theme.crimson).clipShape(Capsule())
        }
        .frame(maxWidth: .infinity).padding(36)
    }
}

struct SectionTitle: View {
    let title: String
    var body: some View {
        HStack(spacing: 8) {
            RoundedRectangle(cornerRadius: 2).fill(Theme.crimson).frame(width: 4, height: 18)
            Text(title).font(.system(size: 18, weight: .bold)).foregroundColor(.white)
        }
    }
}
