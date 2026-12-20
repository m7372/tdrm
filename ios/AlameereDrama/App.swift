import SwiftUI
import AVFoundation

@main
struct AlameereApp: App {
    init() {
        Api.purgeOld()
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)

        let nav = UINavigationBarAppearance()
        nav.configureWithOpaqueBackground()
        nav.backgroundColor = Theme.uiBg
        nav.shadowColor = .clear
        nav.titleTextAttributes = [.foregroundColor: UIColor.white]
        nav.largeTitleTextAttributes = [.foregroundColor: UIColor.white]
        UINavigationBar.appearance().standardAppearance = nav
        UINavigationBar.appearance().scrollEdgeAppearance = nav
        UINavigationBar.appearance().compactAppearance = nav
        UINavigationBar.appearance().tintColor = UIColor(red: 0.93, green: 0.74, blue: 0.38, alpha: 1)

        let tab = UITabBarAppearance()
        tab.configureWithOpaqueBackground()
        tab.backgroundColor = UIColor(red: 0.06, green: 0.065, blue: 0.09, alpha: 1)
        UITabBar.appearance().standardAppearance = tab
        UITabBar.appearance().scrollEdgeAppearance = tab
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(\.layoutDirection, .rightToLeft)
                .preferredColorScheme(.dark)
        }
    }
}

struct RootView: View {
    @StateObject private var router = Router()

    var body: some View {
        TabView {
            NavigationView { HomeView() }
                .navigationViewStyle(.stack)
                .tabItem { Label("الرئيسية", systemImage: "house.fill") }
            NavigationView { GridScreen(title: "المسلسلات التركية", feed: .krSeries) }
                .navigationViewStyle(.stack)
                .tabItem { Label("التركي", systemImage: "tv.fill") }
            NavigationView { CategoriesView() }
                .navigationViewStyle(.stack)
                .tabItem { Label("الأقسام", systemImage: "square.grid.2x2.fill") }
            NavigationView { SearchView() }
                .navigationViewStyle(.stack)
                .tabItem { Label("البحث", systemImage: "magnifyingglass") }
        }
        .accentColor(Theme.gold)
        .environmentObject(router)
        .fullScreenCover(item: $router.play) { req in
            PlayerView(req: req).environment(\.layoutDirection, .rightToLeft)
        }
    }
}
