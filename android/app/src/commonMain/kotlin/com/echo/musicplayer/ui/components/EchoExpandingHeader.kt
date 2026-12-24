package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import com.echo.musicplayer.ui.navigation.EchoScreen
import com.echo.musicplayer.ui.theme.EchoHeaderBorder
import com.echo.musicplayer.ui.theme.EchoHeaderSurface
import com.echo.musicplayer.ui.theme.EchoHeaderSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoHeaderText
import com.echo.musicplayer.ui.theme.EchoHeaderTextSecondary
import com.echo.musicplayer.ui.theme.EchoFontFamily
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.localizedScreenTitle
import kotlin.math.abs

data class EchoNavigationItem(
    val title: String,
    val icon: ImageVector,
    val screen: EchoScreen
)

/**
 * Custom Expanding Header Navigation with Responsive Vertical Scrolling:
 * - The compact header itself physically transforms downward into the rounded navigation panel.
 * - Collapsed state: 58dp high, displays current page title (e.g. HOME, ARTIST) & search icon.
 * - Expanded state: Dynamically calculates its available height based on the device screen dimensions.
 *   Provides smooth touch vertical scrolling so every item down to SETTINGS is fully accessible.
 * - Pinned top row: PROFILE title, Profile icon, and collapse button remain fixed at top.
 * - Entire surface is interactive:
 *     - When collapsed: tapping or swiping down expands the menu.
 *     - When expanded: tapping the top row, swiping up on the top row, clicking the collapse button,
 *       or tapping the background scrim collapses the menu.
 *     - Scrolling within navigation items smoothly scrolls the items list without accidental dismissal.
 * - Preserves exact ECHO colors (#2D2328), rounded bottom corners (26dp), typography, and spring animations.
 */
@Composable
fun EchoExpandingHeader(
    currentScreen: EchoScreen,
    originatingScreen: EchoScreen,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onNavigate: (EchoScreen) -> Unit,
    onSearchClick: () -> Unit = {},
    showSearchIcon: Boolean = true,
    initialScrollToBottom: Boolean = false,
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    val navItems = listOf(
        EchoNavigationItem(s.navHome, Icons.Rounded.Home, EchoScreen.Home),
        EchoNavigationItem(s.navPlaylist, Icons.AutoMirrored.Rounded.QueueMusic, EchoScreen.Playlist),
        EchoNavigationItem(s.navArtist, Icons.Rounded.People, EchoScreen.Artists),
        EchoNavigationItem(s.navHistory, Icons.Rounded.History, EchoScreen.History),
        EchoNavigationItem(s.navSettings, Icons.Rounded.Settings, EchoScreen.Settings)
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 6.dp.sdp)
    ) {
        val windowInfo = LocalGrapheneWindowInfo.current
        val screenHeight = maxHeight
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val collapsedContentHeight = 62.dp.sdp
        val collapsedHeight = statusBarTop + collapsedContentHeight
        val expandedBaseHeight = statusBarTop + 368.dp.sdp
        val minExpandedHeight = statusBarTop + 210.dp.sdp
        // Calculate responsive max allowed height: leave room for bottom mini-player and safe area
        val maxAllowedExpandedHeight = (screenHeight - navBarBottom - 88.dp.sdp).coerceAtLeast(minExpandedHeight)
        // Natural ideal height to display all 5 items comfortably without clipping on 20:9 screens
        val targetExpandedHeight = expandedBaseHeight.coerceAtMost(maxAllowedExpandedHeight)

        val expandProgress by animateFloatAsState(
            targetValue = if (isExpanded) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 480f
            ),
            label = "headerExpandProgress"
        )
        val density = LocalDensity.current
        val collapsedHeightPx = with(density) { collapsedHeight.toPx() }
        val expandedHeightPx = with(density) { targetExpandedHeight.toPx() }
        val travelDistancePx = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(0f)
        val expandedShape = RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomStart = 26.dp.sdp,
            bottomEnd = 26.dp.sdp
        )
        val collapsedShape = RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomStart = 26.dp.sdp,
            bottomEnd = 26.dp.sdp
        )

        // Title to display when collapsed (shows originating screen on Now Playing, or current screen title)
        val displayTitle = if (currentScreen == EchoScreen.NowPlaying) {
            localizedScreenTitle(originatingScreen, s)
        } else {
            localizedScreenTitle(currentScreen, s)
        }

        val scrollState = rememberScrollState()

        // Reset scroll position to top when menu collapses
        LaunchedEffect(isExpanded) {
            if (!isExpanded) {
                scrollState.scrollTo(0)
            }
        }

        // Programmatic scroll-to-bottom for verification testing
        if (initialScrollToBottom) {
            LaunchedEffect(scrollState.maxValue) {
                if (scrollState.maxValue > 0) {
                    scrollState.scrollTo(scrollState.maxValue)
                }
            }
        }

        // When collapsed, tapping anywhere on the header or swiping down expands it.
        val collapsedGestureModifier = if (!isExpanded) {
            Modifier
                .pointerInput(Unit) {
                    var totalDragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDragY = 0f },
                        onDragEnd = {
                            if (totalDragY > 15f) {
                                onToggleExpanded()
                            }
                            totalDragY = 0f
                        },
                        onDragCancel = { totalDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            totalDragY += dragAmount
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onToggleExpanded()
                }
        } else {
            Modifier
        }

        val glassSurface = LocalAppGlassSurface.current
        val headerDrawerFill = when (glassSurface.appStyleMode) {
            AppStyleMode.DEFAULT_THEME -> EchoHeaderSurface
            AppStyleMode.AMBIENT_THEME -> EchoHeaderSurface
            AppStyleMode.FROST_GLASS_THEME -> EchoHeaderSurface.copy(alpha = 0.86f)
        }
        val headerBarFill = when (glassSurface.appStyleMode) {
            AppStyleMode.DEFAULT_THEME -> EchoHeaderSurface
            AppStyleMode.AMBIENT_THEME -> EchoHeaderSurface
            AppStyleMode.FROST_GLASS_THEME -> EchoHeaderSurface.copy(alpha = 0.72f)
        }
        val headerRimBrush = remember(glassSurface.appStyleMode) {
            if (glassSurface.appStyleMode == AppStyleMode.FROST_GLASS_THEME) {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.45f to Color.Transparent,
                    0.78f to Color.White.copy(alpha = 0.14f),
                    1.0f to Color.White.copy(alpha = 0.24f)
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.45f to Color.Transparent,
                    0.78f to Color.White.copy(alpha = 0.08f),
                    1.0f to Color.White.copy(alpha = 0.14f)
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(if (windowInfo.isTablet) Modifier.widthIn(max = 960.dp).fillMaxWidth() else Modifier.fillMaxWidth())
        ) {
            // GPU-translated Expanded Drawer Panel (zero per-frame height relayout on 90Hz+ displays)
            if (isExpanded || expandProgress > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(targetExpandedHeight)
                        .graphicsLayer {
                            translationY = -travelDistancePx * (1f - expandProgress)
                            alpha = expandProgress.coerceIn(0f, 1f)
                            shape = expandedShape
                            clip = true
                            shadowElevation = 0f
                        }
                        .background(headerDrawerFill)
                        .border(
                            width = 1.dp.sdp,
                            brush = headerRimBrush,
                            shape = expandedShape
                        )
                        .padding(
                            start = 18.dp.sdp,
                            end = 18.dp.sdp,
                            top = collapsedHeight,
                            bottom = 12.dp.sdp
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 4.dp.sdp)
                    ) {
                        Spacer(modifier = Modifier.height(6.dp.sdp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState),
                                verticalArrangement = Arrangement.spacedBy(6.dp.sdp)
                            ) {
                                navItems.forEach { item ->
                                    val isSelected = currentScreen == item.screen
                                    val navInteraction = remember { MutableInteractionSource() }
                                    val navBg by animateColorAsState(
                                        targetValue = if (isSelected) EchoHeaderSurfaceVariant else EchoHeaderSurface,
                                        animationSpec = tween(
                                            durationMillis = 240,
                                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                        ),
                                        label = "navItemBg"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .echoPressScale(navInteraction, 0.97f)
                                            .clip(RoundedCornerShape(14.dp.sdp))
                                            .background(navBg)
                                            .clickable(
                                                interactionSource = navInteraction,
                                                indication = ripple(),
                                                enabled = isExpanded,
                                                onClick = { onNavigate(item.screen) }
                                            )
                                            .padding(horizontal = 16.dp.sdp, vertical = 12.dp.sdp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontFamily = EchoFontFamily,
                                            fontSize = 17.sp.ssp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                            color = if (isSelected) EchoHeaderText else EchoHeaderTextSecondary,
                                            letterSpacing = 0.8.sp.ssp,
                                            lineHeight = 22.sp.ssp
                                        )

                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.title,
                                            tint = if (isSelected) EchoHeaderText else EchoHeaderTextSecondary,
                                            modifier = Modifier.size(24.dp.sdp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp.sdp))
                            }

                            if (scrollState.maxValue > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 1.dp)
                                        .width(3.dp)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(EchoHeaderTextSecondary.copy(alpha = 0.45f))
                                )
                            }
                        }
                    }
                }
            }

            // Pinned fixed-height top bar masking the sliding drawer cleanly
            val topBarShape = if (expandProgress > 0.05f) {
                RoundedCornerShape(0.dp)
            } else {
                collapsedShape
            }
            Box(
                modifier = Modifier
                    .zIndex(2f)
                    .fillMaxWidth()
                    .height(collapsedHeight)
                    .shadow(
                        elevation = 8.dp.sdp,
                        shape = topBarShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.24f),
                        spotColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .graphicsLayer {
                        shape = topBarShape
                        clip = true
                        shadowElevation = 0f
                    }
                    .background(headerBarFill)
                    .then(
                        if (expandProgress <= 0.05f) {
                            Modifier.border(1.dp.sdp, headerRimBrush, topBarShape)
                        } else {
                            Modifier
                        }
                    )
                    .then(collapsedGestureModifier)
                    .padding(
                        start = 18.dp.sdp,
                        end = 18.dp.sdp,
                        top = statusBarTop
                    ),
                contentAlignment = Alignment.Center
            ) {
                val userAvatarUri by EchoPreferencesManager.instance.userAvatarUri.collectAsState()
                val profileEntryInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(collapsedContentHeight)
                        .then(
                            if (isExpanded) {
                                Modifier.pointerInput(Unit) {
                                    detectVerticalDragGestures { _, dragAmount ->
                                        if (dragAmount < -15f) {
                                            onToggleExpanded()
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isExpanded) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .echoPressScale(profileEntryInteraction, 0.97f)
                                .clip(RoundedCornerShape(14.dp.sdp))
                                .clickable(
                                    interactionSource = profileEntryInteraction,
                                    indication = null
                                ) {
                                    onNavigate(EchoScreen.Profile)
                                }
                                .padding(end = 10.dp.sdp, top = 4.dp.sdp, bottom = 4.dp.sdp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = s.navProfile,
                                fontFamily = EchoFontFamily,
                                fontSize = 25.sp.ssp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EchoHeaderText,
                                letterSpacing = 0.8.sp.ssp,
                                lineHeight = 30.sp.ssp
                            )
                            if (!userAvatarUri.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp.sdp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, EchoHeaderText, CircleShape)
                                ) {
                                    GrapheneCoverMedia(
                                        coverUri = userAvatarUri.orEmpty(),
                                        mediaType = detectCoverMediaType(userAvatarUri.orEmpty()),
                                        contentDescription = s.navProfile,
                                        enableVideoPlayback = isExpanded,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "Profile",
                                    tint = EchoHeaderText,
                                    modifier = Modifier.size(28.dp.sdp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp.sdp))
                        val collapseInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = onToggleExpanded,
                            interactionSource = collapseInteraction,
                            modifier = Modifier
                                .size(32.dp.sdp)
                                .echoPressScale(collapseInteraction, 0.90f)
                                .clip(CircleShape)
                                .background(EchoHeaderSurfaceVariant)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Collapse",
                                tint = EchoHeaderText,
                                modifier = Modifier.size(22.dp.sdp)
                            )
                        }
                    } else {
                        Text(
                            text = displayTitle,
                            fontFamily = EchoFontFamily,
                            fontSize = 25.sp.ssp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EchoHeaderText,
                            letterSpacing = 0.8.sp.ssp,
                            lineHeight = 30.sp.ssp
                        )

                        if (currentScreen != EchoScreen.NowPlaying && showSearchIcon) {
                            val headerSearchInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = onSearchClick,
                                interactionSource = headerSearchInteraction,
                                modifier = Modifier
                                    .size(40.dp.sdp)
                                    .echoPressScale(headerSearchInteraction, 0.90f)
                            ) {
                                EchoSearchLensIcon(
                                    tint = EchoHeaderText,
                                    size = 28.dp.sdp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
