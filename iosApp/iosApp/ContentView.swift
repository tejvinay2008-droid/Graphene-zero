import SwiftUI
import UIKit
import GrapheneKit

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    private var backdropColor: Color {
        switch IosGrapheneContainer.shared.currentBackdropStyleKey() {
        case "stage_dark":
            return Color(red: 0x19 / 255.0, green: 0x16 / 255.0, blue: 0x1B / 255.0)
        case "light":
            return Color(red: 0xEF / 255.0, green: 0xEE / 255.0, blue: 0xED / 255.0)
        case "amoled":
            return .black
        default:
            return Color(red: 0x4C / 255.0, green: 0x4B / 255.0, blue: 0x4D / 255.0)
        }
    }

    var body: some View {
        ZStack {
            backdropColor.ignoresSafeArea()
            ComposeView()
                .ignoresSafeArea(.keyboard)
        }
        .preferredColorScheme(.dark)
    }
}
