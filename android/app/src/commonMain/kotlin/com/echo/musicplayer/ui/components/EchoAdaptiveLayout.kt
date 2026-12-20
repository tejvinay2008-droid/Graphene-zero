package com.echo.musicplayer.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val GRAPHENE_BASELINE_WIDTH_DP = 412f
const val GRAPHENE_BASELINE_HEIGHT_DP = 915f
const val GRAPHENE_BASELINE_ASPECT_RATIO = GRAPHENE_BASELINE_WIDTH_DP / GRAPHENE_BASELINE_HEIGHT_DP

/**
 * Universal proportional scaling model anchored to the `412dp x 915dp` baseline without
 * 20:9 letterboxing:
 * - Phones (`widthDp < 600dp`): width-based scale clamped cleanly to `0.85f..1.08f` so compact
 *   16:9 / 18:9 phones never shrink below readable sizes.
 * - Tablets / wide windows (`widthDp >= 600dp`): damped shortest-side scale clamped cleanly to
 *   `0.95f..1.20f` so typography, cards, and controls feel native across all tablets.
 */
@Immutable
data class GrapheneProportionalScale(
    val windowWidthDp: Dp,
    val windowHeightDp: Dp,
    val viewportWidthDp: Dp,
    val isWideViewport: Boolean,
    val widthScale: Float,
    val heightScale: Float,
    val uiScale: Float
)

/**
 * Reactive viewport classification driven strictly by live window dimensions so the universal
 * app adapts seamlessly across tablets (`4:3`, `3:2`, `16:10`, `16:9`), foldables, split-screen,
 * tall phones (`20:9`, `21:9`), and compact mobiles (`16:9`, `18:9`).
 */
@Immutable
data class GrapheneWindowInfo(
    val windowWidthDp: Dp,
    val windowHeightDp: Dp,
    val aspectRatio: Float,
    val isTablet: Boolean,
    val isExpanded: Boolean,
    val isLandscape: Boolean,
    val isCompactHeight: Boolean,
    val isNarrowPhone: Boolean,
    val gridColumns: Int
)

/**
 * Adaptive window metrics preserved alongside [GrapheneProportionalScale] and [GrapheneWindowInfo].
 */
@Immutable
data class EchoAdaptiveMetrics(
    val widthDp: Dp,
    val heightDp: Dp,
    val isCompactWidth: Boolean,
    val isWideWidth: Boolean,
    val isExpandedWidth: Boolean,
    val isCompactHeight: Boolean,
    val horizontalPadding: Dp,
    val gridColumns: Int,
    val gridSpacing: Dp,
    val maxContentWidth: Dp
)

fun computeGrapheneWindowInfo(
    widthDp: Dp,
    heightDp: Dp
): GrapheneWindowInfo {
    val safeW = if (widthDp.value.isFinite()) widthDp.value.coerceAtLeast(1f) else GRAPHENE_BASELINE_WIDTH_DP
    val safeH = if (heightDp.value.isFinite()) heightDp.value.coerceAtLeast(1f) else GRAPHENE_BASELINE_HEIGHT_DP
    val isLandscape = safeW > safeH
    val isTablet = safeW >= 600f
    val isExpanded = safeW >= 840f
    val isCompactHeight = safeH < 720f || (!isLandscape && (safeH / safeW) < 1.85f)
    val isNarrowPhone = safeW < 375f
    val gridColumns = if (isTablet) {
        (safeW / 215f).toInt().coerceIn(2, 4)
    } else {
        2
    }
    return GrapheneWindowInfo(
        windowWidthDp = safeW.dp,
        windowHeightDp = safeH.dp,
        aspectRatio = (safeW / safeH).coerceAtLeast(0.1f),
        isTablet = isTablet,
        isExpanded = isExpanded,
        isLandscape = isLandscape,
        isCompactHeight = isCompactHeight,
        isNarrowPhone = isNarrowPhone,
        gridColumns = gridColumns
    )
}

fun computeProportionalScale(
    widthDp: Dp,
    heightDp: Dp
): GrapheneProportionalScale {
    val safeW = if (widthDp.value.isFinite()) widthDp.value.coerceAtLeast(1f) else GRAPHENE_BASELINE_WIDTH_DP
    val safeH = if (heightDp.value.isFinite()) heightDp.value.coerceAtLeast(1f) else GRAPHENE_BASELINE_HEIGHT_DP
    val isWideViewport = safeW >= 600f
    val isTinyBubble = safeW < 340f || safeH < 520f
    val widthScale = safeW / GRAPHENE_BASELINE_WIDTH_DP
    val heightScale = safeH / GRAPHENE_BASELINE_HEIGHT_DP
    val rawScale = when {
        isWideViewport -> {
            val shortestSide = minOf(safeW, safeH)
            (1.0f + ((shortestSide - 600f) / 1400f)).coerceIn(0.95f, 1.20f)
        }
        isTinyBubble -> {
            minOf(widthScale, safeH / 640f).coerceIn(0.72f, 1.08f)
        }
        else -> {
            widthScale.coerceIn(0.85f, 1.08f)
        }
    }
    val uiScale = if (rawScale.isFinite()) rawScale.coerceIn(0.72f, 1.20f) else 1f
    return GrapheneProportionalScale(
        windowWidthDp = safeW.dp,
        windowHeightDp = safeH.dp,
        viewportWidthDp = safeW.dp,
        isWideViewport = isWideViewport,
        widthScale = widthScale,
        heightScale = heightScale,
        uiScale = uiScale
    )
}

@Composable
fun rememberProportionalScale(
    widthDp: Dp,
    heightDp: Dp
): GrapheneProportionalScale =
    remember(widthDp, heightDp) {
        computeProportionalScale(widthDp = widthDp, heightDp = heightDp)
    }

@Composable
fun rememberGrapheneWindowInfo(
    widthDp: Dp,
    heightDp: Dp
): GrapheneWindowInfo =
    remember(widthDp, heightDp) {
        computeGrapheneWindowInfo(widthDp = widthDp, heightDp = heightDp)
    }

fun computeEchoAdaptiveMetrics(
    widthDp: Dp,
    heightDp: Dp
): EchoAdaptiveMetrics {
    val scale = computeProportionalScale(widthDp, heightDp)
    val windowInfo = computeGrapheneWindowInfo(widthDp, heightDp)
    val uiScale = scale.uiScale
    val basePad = when {
        windowInfo.isExpanded -> 24f
        windowInfo.isTablet -> 20f
        windowInfo.isNarrowPhone -> 12f
        else -> 14f
    }
    return EchoAdaptiveMetrics(
        widthDp = widthDp,
        heightDp = heightDp,
        isCompactWidth = windowInfo.isNarrowPhone,
        isWideWidth = windowInfo.isTablet,
        isExpandedWidth = windowInfo.isExpanded,
        isCompactHeight = windowInfo.isCompactHeight,
        horizontalPadding = (basePad * uiScale).coerceAtLeast(4f).dp,
        gridColumns = windowInfo.gridColumns,
        gridSpacing = ((if (windowInfo.isTablet) 14f else 10f) * uiScale).coerceAtLeast(4f).dp,
        maxContentWidth = windowInfo.windowWidthDp
    )
}

val LocalGrapheneScale = compositionLocalOf { 1f }

val LocalGrapheneProportionalScale = compositionLocalOf {
    computeProportionalScale(
        widthDp = GRAPHENE_BASELINE_WIDTH_DP.dp,
        heightDp = GRAPHENE_BASELINE_HEIGHT_DP.dp
    )
}

val LocalGrapheneWindowInfo = compositionLocalOf {
    computeGrapheneWindowInfo(
        widthDp = GRAPHENE_BASELINE_WIDTH_DP.dp,
        heightDp = GRAPHENE_BASELINE_HEIGHT_DP.dp
    )
}

val LocalEchoAdaptiveMetrics = compositionLocalOf {
    computeEchoAdaptiveMetrics(
        widthDp = GRAPHENE_BASELINE_WIDTH_DP.dp,
        heightDp = GRAPHENE_BASELINE_HEIGHT_DP.dp
    )
}

val Dp.sdp: Dp
    @Composable
    @ReadOnlyComposable
    get() = (this.value * LocalGrapheneScale.current).dp

val Int.sdp: Dp
    @Composable
    @ReadOnlyComposable
    get() = (this.toFloat() * LocalGrapheneScale.current).dp

val Double.sdp: Dp
    @Composable
    @ReadOnlyComposable
    get() = (this.toFloat() * LocalGrapheneScale.current).dp

val TextUnit.ssp: TextUnit
    @Composable
    @ReadOnlyComposable
    get() = if (this.isSp) (this.value * LocalGrapheneScale.current).sp else this

val Int.ssp: TextUnit
    @Composable
    @ReadOnlyComposable
    get() = (this.toFloat() * LocalGrapheneScale.current).sp

val Float.ssp: TextUnit
    @Composable
    @ReadOnlyComposable
    get() = (this * LocalGrapheneScale.current).sp

@Composable
fun Modifier.echoHorizontalCutoutPadding(): Modifier =
    this.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
