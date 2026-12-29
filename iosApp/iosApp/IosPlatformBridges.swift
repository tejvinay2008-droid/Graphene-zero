import Foundation
import Photos
import PhotosUI
import UIKit
import UniformTypeIdentifiers
import GrapheneKit

private enum IosViewControllerLookup {
    static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
        let keyWindow = scenes
            .flatMap { $0.windows }
            .first { $0.isKeyWindow } ?? scenes.first?.windows.first
        var top = keyWindow?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    static func configurePopoverIfNeeded(_ controller: UIViewController, sourceView: UIView?) {
        guard let popover = controller.popoverPresentationController, let hostView = sourceView else { return }
        popover.sourceView = hostView
        popover.sourceRect = CGRect(x: hostView.bounds.midX, y: hostView.bounds.midY, width: 1, height: 1)
        popover.permittedArrowDirections = []
    }
}

final class IosImagePickerCoordinator: NSObject, IosImagePickerHost, PHPickerViewControllerDelegate, UIAdaptivePresentationControllerDelegate {
    static let shared = IosImagePickerCoordinator()

    private var activeRequestId: String?

    private override init() {
        super.init()
    }

    func pickImageData(requestId: String) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            if let previousId = self.activeRequestId {
                self.activeRequestId = nil
                IosImagePickerRegistry.shared.completePick(requestId: previousId, data: nil, error: nil)
            }

            guard let presenter = IosViewControllerLookup.topViewController() else {
                IosImagePickerRegistry.shared.completePick(
                    requestId: requestId,
                    data: nil,
                    error: "Unable to find active iOS view controller."
                )
                return
            }

            var config = PHPickerConfiguration(photoLibrary: .shared())
            config.selectionLimit = 1
            config.filter = .images

            let picker = PHPickerViewController(configuration: config)
            picker.delegate = self
            picker.presentationController?.delegate = self
            self.activeRequestId = requestId
            presenter.present(picker, animated: true)
        }
    }

    func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
        guard let requestId = activeRequestId else { return }
        activeRequestId = nil
        IosImagePickerRegistry.shared.completePick(requestId: requestId, data: nil, error: nil)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let requestId = activeRequestId else { return }
        activeRequestId = nil

        guard let provider = results.first?.itemProvider else {
            IosImagePickerRegistry.shared.completePick(requestId: requestId, data: nil, error: nil)
            return
        }

        let preferredType: String
        if provider.hasItemConformingToTypeIdentifier(UTType.gif.identifier) {
            preferredType = UTType.gif.identifier
        } else if provider.hasItemConformingToTypeIdentifier(UTType.image.identifier) {
            preferredType = UTType.image.identifier
        } else {
            IosImagePickerRegistry.shared.completePick(
                requestId: requestId,
                data: nil,
                error: "Selected item is not a supported image."
            )
            return
        }

        provider.loadDataRepresentation(forTypeIdentifier: preferredType) { data, error in
            IosImagePickerRegistry.shared.completePick(
                requestId: requestId,
                data: data,
                error: error?.localizedDescription
            )
        }
    }
}

final class IosRecapExportCoordinator: NSObject, IosRecapExportBridge {
    static let shared = IosRecapExportCoordinator()

    private override init() {
        super.init()
    }

    func shareSummaryText(requestId: String, text: String) {
        DispatchQueue.main.async {
            guard let presenter = IosViewControllerLookup.topViewController() else {
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: false)
                return
            }
            let activity = UIActivityViewController(activityItems: [text], applicationActivities: nil)
            IosViewControllerLookup.configurePopoverIfNeeded(activity, sourceView: presenter.view)
            presenter.present(activity, animated: true) {
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: true)
            }
        }
    }

    func sharePoster(
        requestId: String,
        year: Int32,
        topTrackTitles: [String],
        topArtistNames: [String],
        totalMinutes: Int32,
        artistCount: Int32,
        activeDays: Int32,
        topAlbumTitle: String,
        archetypeTitle: String,
        brandName: String
    ) {
        let image = renderPosterImage(
            year: Int(year),
            topTrackTitles: topTrackTitles,
            topArtistNames: topArtistNames,
            totalMinutes: Int(totalMinutes),
            artistCount: Int(artistCount),
            activeDays: Int(activeDays),
            topAlbumTitle: topAlbumTitle,
            archetypeTitle: archetypeTitle,
            brandName: brandName
        )
        let summary = "My \(year) \(brandName) Wrapped: \(totalMinutes) min • \(artistCount) artists"

        DispatchQueue.main.async {
            guard let presenter = IosViewControllerLookup.topViewController() else {
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: false)
                return
            }
            let activity = UIActivityViewController(activityItems: [image, summary], applicationActivities: nil)
            IosViewControllerLookup.configurePopoverIfNeeded(activity, sourceView: presenter.view)
            presenter.present(activity, animated: true) {
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: true)
            }
        }
    }

    func savePosterToGallery(
        requestId: String,
        year: Int32,
        topTrackTitles: [String],
        topArtistNames: [String],
        totalMinutes: Int32,
        artistCount: Int32,
        activeDays: Int32,
        topAlbumTitle: String,
        archetypeTitle: String,
        brandName: String
    ) {
        let image = renderPosterImage(
            year: Int(year),
            topTrackTitles: topTrackTitles,
            topArtistNames: topArtistNames,
            totalMinutes: Int(totalMinutes),
            artistCount: Int(artistCount),
            activeDays: Int(activeDays),
            topAlbumTitle: topAlbumTitle,
            archetypeTitle: archetypeTitle,
            brandName: brandName
        )

        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized || status == .limited else {
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: false)
                return
            }
            PHPhotoLibrary.shared().performChanges({
                PHAssetChangeRequest.creationRequestForAssetFromImage(image)
            }) { success, _ in
                IosRecapExportRegistry.shared.complete(requestId: requestId, success: success)
            }
        }
    }

    private func renderPosterImage(
        year: Int,
        topTrackTitles: [String],
        topArtistNames: [String],
        totalMinutes: Int,
        artistCount: Int,
        activeDays: Int,
        topAlbumTitle: String,
        archetypeTitle: String,
        brandName: String
    ) -> UIImage {
        let size = CGSize(width: 1080, height: 1560)
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { ctx in
            let cg = ctx.cgContext
            let colors = [
                UIColor(red: 0.075, green: 0.086, blue: 0.125, alpha: 1.0).cgColor,
                UIColor(red: 0.10, green: 0.115, blue: 0.16, alpha: 1.0).cgColor,
                UIColor(red: 0.06, green: 0.07, blue: 0.095, alpha: 1.0).cgColor
            ] as CFArray
            if let gradient = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0.0, 0.5, 1.0]) {
                cg.drawLinearGradient(gradient, start: .zero, end: CGPoint(x: size.width, y: size.height), options: [])
            }

            let cardRect = CGRect(x: 52, y: 68, width: size.width - 104, height: size.height - 136)
            let cardPath = UIBezierPath(roundedRect: cardRect, cornerRadius: 44)
            UIColor(red: 0.09, green: 0.095, blue: 0.13, alpha: 0.72).setFill()
            cardPath.fill()
            UIColor(white: 1.0, alpha: 0.25).setStroke()
            cardPath.lineWidth = 3
            cardPath.stroke()

            let padX: CGFloat = 96
            let labelAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 28, weight: .bold),
                .foregroundColor: UIColor(red: 0.71, green: 0.72, blue: 0.80, alpha: 1.0)
            ]
            let yearAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 108, weight: .bold),
                .foregroundColor: UIColor.white
            ]
            let sectionAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 24, weight: .bold),
                .foregroundColor: UIColor(red: 0.56, green: 0.59, blue: 0.72, alpha: 1.0)
            ]
            let itemAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 30, weight: .semibold),
                .foregroundColor: UIColor.white
            ]

            ("MY YEAR IN MUSIC" as NSString).draw(at: CGPoint(x: padX, y: 120), withAttributes: labelAttrs)
            ("\(year)" as NSString).draw(at: CGPoint(x: padX, y: 168), withAttributes: yearAttrs)

            ("TOP TRACKS" as NSString).draw(at: CGPoint(x: padX, y: 340), withAttributes: sectionAttrs)
            for (idx, title) in topTrackTitles.prefix(5).enumerated() {
                ("\(idx + 1). \(title)" as NSString).draw(
                    in: CGRect(x: padX, y: 386 + CGFloat(idx) * 56, width: size.width - padX * 2, height: 48),
                    withAttributes: itemAttrs
                )
            }

            ("TOP ARTISTS" as NSString).draw(at: CGPoint(x: padX, y: 700), withAttributes: sectionAttrs)
            for (idx, artist) in topArtistNames.prefix(5).enumerated() {
                ("\(idx + 1). \(artist)" as NSString).draw(
                    in: CGRect(x: padX, y: 746 + CGFloat(idx) * 56, width: size.width - padX * 2, height: 48),
                    withAttributes: itemAttrs
                )
            }

            let statsLine = "\(totalMinutes) MIN  •  \(artistCount) ARTISTS  •  \(activeDays) DAYS"
            (statsLine as NSString).draw(at: CGPoint(x: padX, y: 1080), withAttributes: labelAttrs)

            if !topAlbumTitle.isEmpty {
                ("TOP ALBUM: \(topAlbumTitle)" as NSString).draw(
                    in: CGRect(x: padX, y: 1150, width: size.width - padX * 2, height: 48),
                    withAttributes: itemAttrs
                )
            }
            if !archetypeTitle.isEmpty {
                ("ARCHETYPE: \(archetypeTitle)" as NSString).draw(
                    in: CGRect(x: padX, y: 1210, width: size.width - padX * 2, height: 48),
                    withAttributes: itemAttrs
                )
            }
            (brandName as NSString).draw(at: CGPoint(x: padX, y: 1380), withAttributes: sectionAttrs)
        }
    }
}
