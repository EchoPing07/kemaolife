import SwiftUI
import UserNotifications

@main
struct KemaolifeApp: App {
    @StateObject private var model = AppModel()
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage(ColorMode.storageKey) private var colorModeRaw = ColorMode.system.rawValue

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .preferredColorScheme(preferredColorScheme)
                .task {
                    await model.start()
                }
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active {
                        Task { await model.onSceneActive() }
                    }
                }
        }
    }

    private var preferredColorScheme: ColorScheme? {
        switch ColorMode.resolve(colorModeRaw) {
        case .light: return .light
        case .dark: return .dark
        case .system: return nil
        }
    }
}

struct RootView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        TabView(selection: $model.selectedTab) {
            TimetableView()
                .tabItem { Label("课表", systemImage: "calendar") }
                .tag(0)
            OverviewView()
                .tabItem { Label("速览", systemImage: "square.grid.2x2") }
                .tag(1)
            ServicesView()
                .tabItem { Label("服务", systemImage: "square.stack.3d.up") }
                .tag(2)
            SettingsView()
                .tabItem { Label("设置", systemImage: "gearshape") }
                .tag(3)
        }
        .alert("提示", isPresented: Binding(get: { model.banner != nil }, set: { if !$0 { model.banner = nil } })) {
            Button("好", role: .cancel) { model.banner = nil }
        } message: {
            Text(model.banner ?? "")
        }
    }
}
