import SwiftUI
import GrapheneKit

@main
struct GrapheneZeroApp: App {
    init() {
        IosGrapheneContainer.shared.doInit(mediaBridge: IosAudioEngine.shared)
        PlatformAudioEffectManager.shared.attachBridge(bridge: IosAudioEngine.shared)
        IosImagePickerRegistry.shared.attachHost(pickerHost: IosImagePickerCoordinator.shared)
        IosRecapExportRegistry.shared.attachBridge(exportBridge: IosRecapExportCoordinator.shared)
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
