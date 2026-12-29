import Foundation
import AVFoundation
import MediaPlayer
import UIKit
import GrapheneKit

final class PlayerContainerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }

    var playerLayer: AVPlayerLayer {
        return layer as! AVPlayerLayer
    }
}

final class IosAudioEngine: NSObject, IosMediaPlayerBridge, IosAudioEffectBridge {
    static let shared = IosAudioEngine()

    /// AVPlayer streams directly over HTTP/HLS without an AVAudioEngine PCM tap,
    /// so real-time 5-band AVAudioUnitEQ DSP is not attached on iOS yet.
    let isHardwareDspSupported: Bool = false
    private lazy var equalizerUnit = AVAudioUnitEQ(numberOfBands: 5)

    private var player: AVPlayer?
    private var timeObserverToken: Any?
    private var itemStatusObservation: NSKeyValueObservation?
    private var bufferEmptyObservation: NSKeyValueObservation?
    private var presentationSizeObservation: NSKeyValueObservation?
    private var itemEndObserver: NSObjectProtocol?
    private weak var activeVideoView: PlayerContainerView?

    private var currentTitle: String = ""
    private var currentArtist: String = ""
    private var currentArtworkUrl: String = ""
    private var currentDurationMs: Int64 = 0
    private var currentPlaybackRate: Float = 1.0

    private override init() {
        super.init()
        configureAudioSession()
        configureRemoteCommandCenter()
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            NSLog("GrapheneZero AVAudioSession error: \(error.localizedDescription)")
        }
    }

    private func configureRemoteCommandCenter() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.playCommand.addTarget { _ in
            IosMediaPlayerRegistry.shared.onRemotePlay()
            return .success
        }

        center.pauseCommand.isEnabled = true
        center.pauseCommand.addTarget { _ in
            IosMediaPlayerRegistry.shared.onRemotePause()
            return .success
        }

        center.togglePlayPauseCommand.isEnabled = true
        center.togglePlayPauseCommand.addTarget { _ in
            IosMediaPlayerRegistry.shared.onRemotePlayPause()
            return .success
        }

        center.nextTrackCommand.isEnabled = true
        center.nextTrackCommand.addTarget { _ in
            IosMediaPlayerRegistry.shared.onRemoteNext()
            return .success
        }

        center.previousTrackCommand.isEnabled = true
        center.previousTrackCommand.addTarget { _ in
            IosMediaPlayerRegistry.shared.onRemotePrevious()
            return .success
        }

        center.changePlaybackPositionCommand.isEnabled = true
        center.changePlaybackPositionCommand.addTarget { event in
            guard let posEvent = event as? MPChangePlaybackPositionCommandEvent else {
                return .commandFailed
            }
            IosMediaPlayerRegistry.shared.onRemoteSeek(positionMs: Int64(posEvent.positionTime * 1000.0))
            return .success
        }
    }

    func loadAndPlay(
        url: String,
        title: String,
        artist: String,
        artworkUrl: String,
        durationMs: Int64,
        isVideo: Bool
    ) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.cleanupObservers()

            guard let resolvedUrl = self.resolvePlayableURL(raw: url) else {
                IosMediaPlayerRegistry.shared.onPlaybackError(message: "Invalid stream URL")
                return
            }

            self.currentTitle = title
            self.currentArtist = artist
            self.currentArtworkUrl = artworkUrl
            self.currentDurationMs = durationMs

            let item = AVPlayerItem(url: resolvedUrl)
            let avPlayer = self.player ?? AVPlayer()
            self.player = avPlayer
            avPlayer.replaceCurrentItem(with: item)

            if isVideo, let videoView = self.activeVideoView {
                videoView.playerLayer.player = avPlayer
                videoView.playerLayer.videoGravity = .resizeAspect
            }

            self.attachObservers(for: avPlayer, item: item, isVideo: isVideo)
            avPlayer.play()
            if abs(self.currentPlaybackRate - 1.0) > 0.01 {
                avPlayer.rate = self.currentPlaybackRate
            }
            self.updateNowPlayingMetadata(
                title: title,
                artist: artist,
                artworkUrl: artworkUrl,
                durationMs: durationMs,
                elapsedMs: 0,
                isPlaying: true
            )
        }
    }

    func play() {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.player?.play()
            if abs(self.currentPlaybackRate - 1.0) > 0.01 {
                self.player?.rate = self.currentPlaybackRate
            }
            let elapsed = self.currentPositionMs()
            self.updateNowPlayingMetadata(
                title: self.currentTitle,
                artist: self.currentArtist,
                artworkUrl: self.currentArtworkUrl,
                durationMs: self.currentDurationMs,
                elapsedMs: elapsed,
                isPlaying: true
            )
            IosMediaPlayerRegistry.shared.onPlaybackStateUpdated(
                isPlaying: true,
                isBuffering: false,
                positionMs: elapsed,
                durationMs: self.currentDurationMs
            )
        }
    }

    func pause() {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.player?.pause()
            let elapsed = self.currentPositionMs()
            self.updateNowPlayingMetadata(
                title: self.currentTitle,
                artist: self.currentArtist,
                artworkUrl: self.currentArtworkUrl,
                durationMs: self.currentDurationMs,
                elapsedMs: elapsed,
                isPlaying: false
            )
            IosMediaPlayerRegistry.shared.onPlaybackStateUpdated(
                isPlaying: false,
                isBuffering: false,
                positionMs: elapsed,
                durationMs: self.currentDurationMs
            )
        }
    }

    func stop() {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.player?.pause()
            self.player?.replaceCurrentItem(with: nil)
            self.cleanupObservers()
            self.currentTitle = ""
            self.currentArtist = ""
            self.currentArtworkUrl = ""
            self.currentDurationMs = 0
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            IosMediaPlayerRegistry.shared.onVideoDimensionsChanged(width: 0, height: 0, active: false)
        }
    }

    func seekTo(positionMs: Int64) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            let target = CMTime(seconds: Double(max(0, positionMs)) / 1000.0, preferredTimescale: 1000)
            self.player?.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
            self.updateNowPlayingMetadata(
                title: self.currentTitle,
                artist: self.currentArtist,
                artworkUrl: self.currentArtworkUrl,
                durationMs: self.currentDurationMs,
                elapsedMs: positionMs,
                isPlaying: (self.player?.rate ?? 0) > 0
            )
        }
    }

    func setPlaybackRate(rate: Float) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            let clamped = max(0.25, min(3.0, rate))
            self.currentPlaybackRate = clamped
            if let player = self.player, player.rate > 0 {
                player.rate = clamped
            }
        }
    }

    func applyAudioEffects(
        band0Db: Float,
        band1Db: Float,
        band2Db: Float,
        band3Db: Float,
        band4Db: Float,
        bassBoostPercent: Int32,
        loudnessGainMb: Int32,
        spatialEnabled: Bool,
        eightDEnabled: Bool
    ) {
        let frequencies: [Float] = [60, 230, 910, 3600, 14000]
        let gains: [Float] = [band0Db, band1Db, band2Db, band3Db, band4Db]
        for index in 0..<min(equalizerUnit.bands.count, gains.count) {
            let band = equalizerUnit.bands[index]
            band.filterType = .parametric
            band.frequency = frequencies[index]
            band.bandwidth = 1.0
            band.gain = max(-12.0, min(12.0, gains[index]))
            band.bypass = false
        }
        equalizerUnit.globalGain = max(0.0, min(15.0, Float(loudnessGainMb) / 100.0))
        _ = bassBoostPercent
        _ = spatialEnabled
        _ = eightDEnabled
    }

    func updateNowPlayingMetadata(
        title: String,
        artist: String,
        artworkUrl: String,
        durationMs: Int64,
        elapsedMs: Int64,
        isPlaying: Bool
    ) {
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title,
            MPMediaItemPropertyArtist: artist,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: Double(max(0, elapsedMs)) / 1000.0,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0
        ]
        if durationMs > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = Double(durationMs) / 1000.0
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    func createVideoContainerView() -> Any? {
        let view = PlayerContainerView()
        view.backgroundColor = .clear
        view.playerLayer.videoGravity = .resizeAspect
        view.playerLayer.player = player
        activeVideoView = view
        return view
    }

    func attachVideoContainerView(view: Any?, activeTrackId: String) {
        guard let container = view as? PlayerContainerView else { return }
        activeVideoView = container
        if container.playerLayer.player !== player {
            container.playerLayer.player = player
        }
    }

    private func resolvePlayableURL(raw: String) -> URL? {
        if raw.hasPrefix("/") {
            return URL(fileURLWithPath: raw)
        }
        return URL(string: raw)
    }

    private func currentPositionMs() -> Int64 {
        guard let time = player?.currentTime(), time.isValid && !time.isIndefinite else { return 0 }
        return Int64(max(0.0, CMTimeGetSeconds(time)) * 1000.0)
    }

    private func attachObservers(for player: AVPlayer, item: AVPlayerItem, isVideo: Bool) {
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserverToken = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] _ in
            guard let self = self else { return }
            let elapsed = self.currentPositionMs()
            let itemDur = item.duration.isNumeric ? Int64(CMTimeGetSeconds(item.duration) * 1000.0) : self.currentDurationMs
            if itemDur > 0 {
                self.currentDurationMs = itemDur
            }
            let playing = player.timeControlStatus == .playing
            let buffering = player.timeControlStatus == .waitingToPlayAtSpecifiedRate
            IosMediaPlayerRegistry.shared.onPlaybackStateUpdated(
                isPlaying: playing,
                isBuffering: buffering,
                positionMs: elapsed,
                durationMs: self.currentDurationMs
            )
        }

        itemStatusObservation = item.observe(\.status, options: [.new]) { [weak self] observedItem, _ in
            guard let self = self else { return }
            if observedItem.status == .failed {
                let err = observedItem.error?.localizedDescription ?? "Stream failed to load"
                IosMediaPlayerRegistry.shared.onPlaybackError(message: err)
            } else if observedItem.status == .readyToPlay && isVideo {
                let size = observedItem.presentationSize
                if size.width > 0 && size.height > 0 {
                    IosMediaPlayerRegistry.shared.onVideoDimensionsChanged(
                        width: Int32(size.width),
                        height: Int32(size.height),
                        active: true
                    )
                }
            }
        }

        bufferEmptyObservation = item.observe(\.isPlaybackBufferEmpty, options: [.new]) { [weak self] observedItem, _ in
            guard let self = self else { return }
            IosMediaPlayerRegistry.shared.onPlaybackStateUpdated(
                isPlaying: player.timeControlStatus == .playing,
                isBuffering: observedItem.isPlaybackBufferEmpty,
                positionMs: self.currentPositionMs(),
                durationMs: self.currentDurationMs
            )
        }

        presentationSizeObservation = item.observe(\.presentationSize, options: [.new]) { observedItem, _ in
            let size = observedItem.presentationSize
            if isVideo && size.width > 0 && size.height > 0 {
                IosMediaPlayerRegistry.shared.onVideoDimensionsChanged(
                    width: Int32(size.width),
                    height: Int32(size.height),
                    active: true
                )
            }
        }

        itemEndObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { _ in
            IosMediaPlayerRegistry.shared.onTrackEnded()
        }
    }

    private func cleanupObservers() {
        if let token = timeObserverToken {
            player?.removeTimeObserver(token)
            timeObserverToken = nil
        }
        itemStatusObservation?.invalidate()
        itemStatusObservation = nil
        bufferEmptyObservation?.invalidate()
        bufferEmptyObservation = nil
        presentationSizeObservation?.invalidate()
        presentationSizeObservation = nil
        if let endObs = itemEndObserver {
            NotificationCenter.default.removeObserver(endObs)
            itemEndObserver = nil
        }
    }
}
