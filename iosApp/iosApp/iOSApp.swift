import SwiftUI
import GrapheneKit

@main
struct GrapheneZeroApp: App {
    init() {
        IosGrapheneContainer.shared.doInit(mediaBridge: IosAudioEngine.shared)
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
