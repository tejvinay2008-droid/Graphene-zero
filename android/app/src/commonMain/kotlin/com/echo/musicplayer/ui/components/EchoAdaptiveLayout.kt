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
 * Unified proportional scaling model anchored to the Nothing Phone (2a) Plus reference
 * logical viewport (`412dp x 915dp`, `1080 x 2412` px, `20:9`).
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
 * Legacy-compatible adaptive window summary preserved alongside [GrapheneProportionalScale].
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

fun computeProportionalScale(widthDp: Dp, heightDp: Dp): GrapheneProportionalScale {
    val safeW = widthDp.value.coerceAtLeast(1f)
    val safeH = heightDp.value.coerceAtLeast(1f)
    val isWideViewport = safeW > 600f
    // Wide screens & tablets render inside a centered 20:9 container matching Nothing Phone (2a) Plus.
    val constrainedW = if (isWideViewport) {
        minOf(safeW, safeH * GRAPHENE_BASELINE_ASPECT_RATIO)
    } else {
        safeW
    }
    val widthScale = constrainedW / GRAPHENE_BASELINE_WIDTH_DP
    val heightScale = safeH / GRAPHENE_BASELINE_HEIGHT_DP
    val uiScale = minOf(widthScale, heightScale).coerceIn(0.42f, 1.85f)
    return GrapheneProportionalScale(
        windowWidthDp = widthDp,
        windowHeightDp = heightDp,
        viewportWidthDp = constrainedW.dp,
        isWideViewport = isWideViewport,
        widthScale = widthScale,
        heightScale = heightScale,
        uiScale = uiScale
    )
}

@Composable
fun rememberProportionalScale(widthDp: Dp, heightDp: Dp): GrapheneProportionalScale =
    remember(widthDp, heightDp) {
        computeProportionalScale(widthDp = widthDp, heightDp = heightDp)
    }

fun computeEchoAdaptiveMetrics(widthDp: Dp, heightDp: Dp): EchoAdaptiveMetrics {
    val scale = computeProportionalScale(widthDp, heightDp)
    val uiScale = scale.uiScale
    return EchoAdaptiveMetrics(
        widthDp = widthDp,
        heightDp = heightDp,
        isCompactWidth = scale.viewportWidthDp < 360.dp,
        isWideWidth = scale.isWideViewport,
        isExpandedWidth = widthDp >= 840.dp,
        isCompactHeight = heightDp < 680.dp,
        horizontalPadding = (14f * uiScale).dp,
        gridColumns = 2,
        gridSpacing = (10f * uiScale).dp,
        maxContentWidth = scale.viewportWidthDp
    )
}

val LocalGrapheneScale = compositionLocalOf { 1f }

val LocalGrapheneProportionalScale = compositionLocalOf {
    computeProportionalScale(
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
