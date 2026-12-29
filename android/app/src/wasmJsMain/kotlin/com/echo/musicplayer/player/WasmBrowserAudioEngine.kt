package com.echo.musicplayer.player

import kotlinx.browser.document
import org.w3c.dom.HTMLAudioElement
import org.w3c.dom.events.Event

@JsFun("(el, onErr) => { try { const p = el.play(); if (p && typeof p.catch === 'function') { p.catch((e) => onErr(String((e && e.message) ? e.message : (e || 'Browser playback blocked')))); } } catch (e) { onErr(String((e && e.message) ? e.message : (e || 'Browser playback error'))); } }")
private external fun jsSafePlay(element: HTMLAudioElement, onError: (String) -> Unit)

@JsFun("(el) => { const d = el.duration; return (typeof d === 'number' && Number.isFinite(d) && d > 0) ? Math.round(d * 1000) : 0; }")
private external fun jsDurationMs(element: HTMLAudioElement): Double

@JsFun("(el) => { const t = el.currentTime; return (typeof t === 'number' && Number.isFinite(t) && t >= 0) ? Math.round(t * 1000) : 0; }")
private external fun jsCurrentTimeMs(element: HTMLAudioElement): Double

@JsFun("(el) => (el.error && el.error.message) ? String(el.error.message) : (el.error ? ('Media error code ' + el.error.code) : 'Audio playback error')")
private external fun jsMediaErrorMessage(element: HTMLAudioElement): String

/**
 * Real HTML5 `<audio>` media engine for `wasmJsMain` replacing the timer-only fallback
 * with browser-backed playback, seeking, speed control, and live DOM telemetry.
 */
class WasmBrowserAudioEngine(
    private val onStateChanged: (isPlaying: Boolean, isBuffering: Boolean, positionMs: Long, durationMs: Long) -> Unit,
    private val onTrackEnded: () -> Unit,
    private val onError: (String) -> Unit
) {
    private var audioElement: HTMLAudioElement? = null
    private var currentUrl: String = ""
    private var currentRate: Float = 1f

    private fun ensureAudioElement(): HTMLAudioElement? {
        audioElement?.let { return it }
        val el = (document.createElement("audio") as? HTMLAudioElement) ?: return null
        el.preload = "auto"
        el.style.display = "none"
        document.body?.appendChild(el)

        val emitProgress = { _: Event ->
            onStateChanged(
                !el.paused && !el.ended,
                el.readyState < 3 && !el.paused && !el.ended,
                jsCurrentTimeMs(el).toLong().coerceAtLeast(0L),
                jsDurationMs(el).toLong().coerceAtLeast(0L)
            )
        }

        el.addEventListener("playing", {
            onStateChanged(
                true,
                false,
                jsCurrentTimeMs(el).toLong().coerceAtLeast(0L),
                jsDurationMs(el).toLong().coerceAtLeast(0L)
            )
        })
        el.addEventListener("pause", {
            onStateChanged(
                false,
                false,
                jsCurrentTimeMs(el).toLong().coerceAtLeast(0L),
                jsDurationMs(el).toLong().coerceAtLeast(0L)
            )
        })
        el.addEventListener("waiting", {
            onStateChanged(
                !el.paused,
                true,
                jsCurrentTimeMs(el).toLong().coerceAtLeast(0L),
                jsDurationMs(el).toLong().coerceAtLeast(0L)
            )
        })
        el.addEventListener("canplay", emitProgress)
        el.addEventListener("loadedmetadata", emitProgress)
        el.addEventListener("durationchange", emitProgress)
        el.addEventListener("timeupdate", emitProgress)
        el.addEventListener("ended", {
            onStateChanged(false, false, jsDurationMs(el).toLong().coerceAtLeast(0L), jsDurationMs(el).toLong().coerceAtLeast(0L))
            onTrackEnded()
        })
        el.addEventListener("error", {
            if (currentUrl.isNotBlank()) {
                onError(jsMediaErrorMessage(el))
            }
        })

        audioElement = el
        return el
    }

    fun loadAndPlay(url: String, playbackRate: Float = currentRate) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            onError("No playable stream URL")
            return
        }
        val el = ensureAudioElement() ?: run {
            onError("Browser audio element unavailable")
            return
        }
        currentRate = playbackRate.coerceIn(0.25f, 3.0f)
        if (currentUrl != cleanUrl) {
            currentUrl = cleanUrl
            el.src = cleanUrl
            el.load()
        } else {
            el.currentTime = 0.0
        }
        el.playbackRate = currentRate.toDouble()
        jsSafePlay(el) { msg -> onError(msg) }
    }

    fun play() {
        val el = audioElement ?: return
        if (currentUrl.isBlank()) return
        el.playbackRate = currentRate.toDouble()
        jsSafePlay(el) { msg -> onError(msg) }
    }

    fun pause() {
        audioElement?.pause()
    }

    fun stop() {
        val el = audioElement ?: return
        el.pause()
        currentUrl = ""
        el.removeAttribute("src")
        el.load()
    }

    fun seekTo(positionMs: Long) {
        val el = audioElement ?: return
        if (currentUrl.isBlank()) return
        el.currentTime = (positionMs.coerceAtLeast(0L) / 1000.0)
    }

    fun setPlaybackRate(rate: Float) {
        currentRate = rate.coerceIn(0.25f, 3.0f)
        audioElement?.playbackRate = currentRate.toDouble()
    }
}
