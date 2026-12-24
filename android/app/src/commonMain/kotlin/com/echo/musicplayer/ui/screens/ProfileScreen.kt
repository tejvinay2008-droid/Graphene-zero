package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformImagePicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.PlatformYouTubeAccountSession
import com.echo.musicplayer.platform.PlatformYouTubeLoginDialog
import com.echo.musicplayer.platform.YouTubeAccountState
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import com.echo.musicplayer.ui.image.isGifCoverBytes
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProfilePreviewTrackItem(
    val track: Track,
    val playCount: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    currentTrack: Track,
    isScreenActive: Boolean = true,
    onBackClick: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenMostListened: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBackupSettings: () -> Unit = {},
    onEditTaste: () -> Unit = {},
    onEditSheetVisibilityChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val prefs = remember { EchoPreferencesManager.instance }
    val repository = remember { MusicRepository.instance }
    val glassSurface = LocalAppGlassSurface.current
    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val miniBarPadding = LocalEchoBottomBarPadding.current

    // User profile state
    val displayName by prefs.userDisplayName.collectAsState()
    val userHandle by prefs.userHandle.collectAsState()
    val userBio by prefs.userBio.collectAsState()
    val avatarUri by prefs.userAvatarUri.collectAsState()
    val bannerUri by prefs.userBannerUri.collectAsState()
    val preferredLanguages by prefs.preferredMusicLanguages.collectAsState()

    // Live repository stats & music picks
    val playlists by repository.playlists.collectAsState()
    val followedArtists by repository.followedArtists.collectAsState()
    val mostListenedEntries by repository.mostListenedTracks.collectAsState()
    val totalPlayCount by repository.totalPlayCount.collectAsState()
    val history by repository.history.collectAsState()
    val tracks by repository.tracks.collectAsState()

    val effectiveTracksPlayed = remember(totalPlayCount, history.size) {
        totalPlayCount.coerceAtLeast(history.size)
    }
    val previewTracks = remember(mostListenedEntries, history, tracks) {
        if (mostListenedEntries.isNotEmpty()) {
            mostListenedEntries
                .distinctBy { it.track.id }
                .take(4)
                .map { ProfilePreviewTrackItem(it.track, it.playCount) }
        } else {
            val fallback = history.map { it.track }.ifEmpty { tracks }
            fallback
                .distinctBy { it.id }
                .take(4)
                .map { ProfilePreviewTrackItem(it, 0) }
        }
    }

    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showYouTubeLoginDialog by remember { mutableStateOf(false) }
    val ytmAccountState by PlatformYouTubeAccountSession.accountState.collectAsState()
    LaunchedEffect(showEditProfileSheet, showYouTubeLoginDialog) {
        onEditSheetVisibilityChanged(showEditProfileSheet || showYouTubeLoginDialog)
    }
    DisposableEffect(Unit) {
        onDispose { onEditSheetVisibilityChanged(false) }
    }

    val cardFill = glassSurface.resolveSurfaceColor(EchoSurface)
    val variantFill = glassSurface.resolveVariantColor(EchoSurfaceVariant)
    val cardBorder = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.55f))
    val analyticsDividerColor = glassSurface.resolveBorderColor(Color(0xFF3F353A))

    val listState = rememberEchoLazyListState(
        scrollKey = "user_profile_screen",
        itemCount = 5
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val horizontalItemPadding = Modifier
            .fillMaxWidth()
            .echoHorizontalCutoutPadding()
            .padding(horizontal = adaptive.horizontalPadding)

        @Composable
        fun CenteredProfileSection(content: @Composable () -> Unit) {
            Box(
                modifier = horizontalItemPadding,
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = if (windowInfo.isTablet) {
                        Modifier
                            .widthIn(max = if (windowInfo.isExpanded) 960.dp else 760.dp)
                            .fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth()
                    }
                ) {
                    content()
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = miniBarPadding + navBottomPadding + 28.dp.sdp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp.sdp)
        ) {
            // 1. Full-Bleed Hero Header with Top Back / Edit Controls & Bottom Identity Block
            item(key = "profile_hero_card", contentType = "profile_hero") {
                ProfileHeroIdentityCard(
                    displayName = displayName,
                    handle = userHandle,
                    bio = userBio,
                    heroCoverUri = bannerUri?.takeIf { it.isNotBlank() } ?: avatarUri?.takeIf { it.isNotBlank() },
                    fallbackTrackArtworkUri = previewTracks.firstOrNull { it.track.artworkUri.isNotBlank() }?.track?.artworkUri
                        ?: currentTrack.takeIf { it.id != "none" && it.artworkUri.isNotBlank() }?.artworkUri,
                    isScreenActive = isScreenActive && !showEditProfileSheet,
                    onBackClick = onBackClick,
                    onEditProfileClick = { showEditProfileSheet = true }
                )
            }

            // 2. Structured 3-Column Listening Analytics Card (Plays | Playlists | Following)
            item(key = "profile_stats_row", contentType = "profile_stats") {
                CenteredProfileSection {
                    ProfileAnalyticsSummaryCard(
                        playsCount = effectiveTracksPlayed,
                        playlistsCount = playlists.size,
                        followingCount = followedArtists.size,
                        cardFill = cardFill,
                        cardBorder = cardBorder,
                        dividerColor = analyticsDividerColor
                    )
                }
            }

            if (windowInfo.isExpanded) {
                // Expanded / Landscape Tablets: Balanced 2-Column Arrangement (Account+Taste+Artists left, MostListened+Actions right)
                item(key = "profile_tablet_two_col", contentType = "profile_tablet_two_col") {
                    CenteredProfileSection {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp.sdp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp.sdp)
                            ) {
                                ProfileYouTubeAccountCard(
                                    accountState = ytmAccountState,
                                    cardFill = cardFill,
                                    variantFill = variantFill,
                                    cardBorder = cardBorder,
                                    onSignInClick = { showYouTubeLoginDialog = true },
                                    onSignOutClick = {
                                        PlatformYouTubeAccountSession.signOut()
                                        PlatformStorage.showToast("Signed out of YouTube Music")
                                    }
                                )
                                ProfileTasteAndArtistsCard(
                                    preferredLanguages = preferredLanguages,
                                    followedArtists = followedArtists,
                                    cardFill = cardFill,
                                    variantFill = variantFill,
                                    cardBorder = cardBorder,
                                    onEditTaste = onEditTaste,
                                    onArtistClick = onOpenArtist
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp.sdp)
                            ) {
                                if (previewTracks.isNotEmpty()) {
                                    ProfileMostListenedPreviewCard(
                                        previewTracks = previewTracks,
                                        currentTrackId = currentTrack.id,
                                        cardFill = cardFill,
                                        variantFill = variantFill,
                                        cardBorder = cardBorder,
                                        dividerColor = glassSurface.dividerColor,
                                        onTrackClick = { clicked ->
                                            GrapheneServices.activePlaybackController().playTrack(
                                                clicked.toTrackItem(),
                                                previewTracks.map { it.track.toTrackItem() }
                                            )
                                            onOpenNowPlaying()
                                        },
                                        onSeeAllMostListened = onOpenMostListened
                                    )
                                }
                                ProfileQuickShortcutsCard(
                                    cardFill = cardFill,
                                    variantFill = variantFill,
                                    cardBorder = cardBorder,
                                    dividerColor = glassSurface.dividerColor,
                                    onOpenMostListened = onOpenMostListened,
                                    onOpenHistory = onOpenHistory,
                                    onOpenSettings = onOpenSettings,
                                    onOpenBackupSettings = onOpenBackupSettings
                                )
                            }
                        }
                    }
                }
            } else {
                // Optional YouTube Music Account Card
                item(key = "profile_ytm_account_card", contentType = "profile_ytm_account") {
                    CenteredProfileSection {
                        ProfileYouTubeAccountCard(
                            accountState = ytmAccountState,
                            cardFill = cardFill,
                            variantFill = variantFill,
                            cardBorder = cardBorder,
                            onSignInClick = { showYouTubeLoginDialog = true },
                            onSignOutClick = {
                                PlatformYouTubeAccountSession.signOut()
                                PlatformStorage.showToast("Signed out of YouTube Music")
                            }
                        )
                    }
                }

                // 3. Music Taste & Top Artists Card (22.sdp corners)
                item(key = "profile_taste_card", contentType = "profile_taste") {
                    CenteredProfileSection {
                        ProfileTasteAndArtistsCard(
                            preferredLanguages = preferredLanguages,
                            followedArtists = followedArtists,
                            cardFill = cardFill,
                            variantFill = variantFill,
                            cardBorder = cardBorder,
                            onEditTaste = onEditTaste,
                            onArtistClick = onOpenArtist
                        )
                    }
                }

                // 4. Most Listened Preview Card (Top 4 Tracks + Play-Count Pills + See All)
                if (previewTracks.isNotEmpty()) {
                    item(key = "profile_most_listened_card", contentType = "profile_most_listened") {
                        CenteredProfileSection {
                            ProfileMostListenedPreviewCard(
                                previewTracks = previewTracks,
                                currentTrackId = currentTrack.id,
                                cardFill = cardFill,
                                variantFill = variantFill,
                                cardBorder = cardBorder,
                                dividerColor = glassSurface.dividerColor,
                                onTrackClick = { clicked ->
                                    GrapheneServices.activePlaybackController().playTrack(
                                        clicked.toTrackItem(),
                                        previewTracks.map { it.track.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                },
                                onSeeAllMostListened = onOpenMostListened
                            )
                        }
                    }
                }

                // 5. Quick Actions Card (22.sdp corners)
                item(key = "profile_shortcuts_card", contentType = "profile_shortcuts") {
                    CenteredProfileSection {
                        ProfileQuickShortcutsCard(
                            cardFill = cardFill,
                            variantFill = variantFill,
                            cardBorder = cardBorder,
                            dividerColor = glassSurface.dividerColor,
                            onOpenMostListened = onOpenMostListened,
                            onOpenHistory = onOpenHistory,
                            onOpenSettings = onOpenSettings,
                            onOpenBackupSettings = onOpenBackupSettings
                        )
                    }
                }
            }
        }

        if (showEditProfileSheet) {
            EditProfileBottomSheet(
                initialName = displayName,
                initialHandle = userHandle,
                initialBio = userBio,
                heroCoverUri = bannerUri?.takeIf { it.isNotBlank() } ?: avatarUri?.takeIf { it.isNotBlank() },
                isPreviewActive = isScreenActive,
                modifier = Modifier.zIndex(20f),
                onDismiss = { showEditProfileSheet = false },
                onSaveText = { newName, newHandle, newBio ->
                    prefs.setUserDisplayName(newName)
                    prefs.setUserHandle(newHandle)
                    prefs.setUserBio(newBio)
                    showEditProfileSheet = false
                },
                onPickCover = {
                    launchProfileMediaPicker(
                        category = "profile_banner",
                        previousPath = prefs.userBannerUri.value.orEmpty(),
                        onSaved = { saved ->
                            prefs.setUserBannerUri(saved)
                        }
                    )
                },
                onClearCover = {
                    prefs.setUserBannerUri(null)
                    prefs.setUserAvatarUri(null)
                }
            )
        }

        if (showYouTubeLoginDialog) {
            PlatformYouTubeLoginDialog(
                onDismiss = { showYouTubeLoginDialog = false },
                onSignedIn = {
                    showYouTubeLoginDialog = false
                    PlatformStorage.showToast("Signed in to YouTube Music")
                }
            )
        }
    }
}

@Composable
private fun ProfileYouTubeAccountCard(
    accountState: YouTubeAccountState,
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    val primaryInteraction = remember { MutableInteractionSource() }
    val secondaryInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, cardBorder, shape)
            .padding(horizontal = 18.dp.sdp, vertical = 16.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(10.dp.sdp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp.sdp)
                    .clip(CircleShape)
                    .background(variantFill)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp.sdp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (accountState.isSignedIn) {
                        accountState.accountLabel.ifBlank { "YouTube Music Account" }
                    } else {
                        "YouTube Music Account"
                    },
                    fontSize = 15.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (accountState.isSignedIn) {
                        accountState.accountSubtitle.ifBlank { "Session stored privately on device" }
                    } else {
                        "Optional sign-in • App works without login"
                    },
                    fontSize = 11.5.sp.ssp,
                    color = Color(0xFFADA5A9),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (accountState.isSignedIn) Color(0x2856D37E) else Color.White.copy(alpha = 0.08f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (accountState.isSignedIn) Color(0x7056D37E) else Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    )
                    .padding(horizontal = 10.dp.sdp, vertical = 4.dp.sdp)
            ) {
                Text(
                    text = if (accountState.isSignedIn) "Connected" else "Signed Out",
                    fontSize = 10.5.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = if (accountState.isSignedIn) Color(0xFF7BE89D) else Color(0xFFADA5A9)
                )
            }
        }

        Text(
            text = if (accountState.isSignedIn) {
                "Your WebView session stays privately inside app storage on this device and is never included in backups or logs."
            } else {
                "Connect optionally for personalized YouTube Music sessions. Local playback, offline downloads, and search remain available without signing in."
            },
            fontSize = 12.sp.ssp,
            lineHeight = 17.sp.ssp,
            color = Color(0xFFD6CFD3)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
        ) {
            if (!accountState.isSignedIn) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .echoPressScale(primaryInteraction, 0.96f)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(
                            interactionSource = primaryInteraction,
                            indication = null,
                            onClick = onSignInClick
                        )
                        .padding(vertical = 10.dp.sdp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign In with YouTube Music",
                        fontSize = 12.5.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1418)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .echoPressScale(primaryInteraction, 0.96f)
                        .clip(RoundedCornerShape(50))
                        .background(variantFill)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .clickable(
                            interactionSource = primaryInteraction,
                            indication = null,
                            onClick = onSignInClick
                        )
                        .padding(vertical = 9.dp.sdp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Switch Account",
                        fontSize = 12.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .echoPressScale(secondaryInteraction, 0.96f)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x28FF6B6B))
                        .border(1.dp, Color(0x66FF6B6B), RoundedCornerShape(50))
                        .clickable(
                            interactionSource = secondaryInteraction,
                            indication = null,
                            onClick = onSignOutClick
                        )
                        .padding(vertical = 9.dp.sdp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign Out",
                        fontSize = 12.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB2B2)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHeroIdentityCard(
    displayName: String,
    handle: String,
    bio: String,
    heroCoverUri: String?,
    fallbackTrackArtworkUri: String?,
    isScreenActive: Boolean,
    onBackClick: () -> Unit,
    onEditProfileClick: () -> Unit
) {
    val resolvedHeroUri = heroCoverUri?.takeIf { it.isNotBlank() }
        ?: fallbackTrackArtworkUri?.takeIf { it.isNotBlank() }

    val backInteraction = remember { MutableInteractionSource() }
    val editInteraction = remember { MutableInteractionSource() }
    val windowInfo = LocalGrapheneWindowInfo.current
    val heroHeightDp = (windowInfo.windowHeightDp * if (windowInfo.isTablet) 0.36f else 0.38f)
        .coerceIn(210.dp, 360.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeightDp)
    ) {
        // Full-bleed hero media (Image / GIF / muted looping Video) with smooth bottom fade into background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White,
                            0.48f to Color.White,
                            0.84f to Color.White.copy(alpha = 0.25f),
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            if (!resolvedHeroUri.isNullOrBlank()) {
                GrapheneCoverMedia(
                    coverUri = resolvedHeroUri,
                    mediaType = detectCoverMediaType(resolvedHeroUri),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    enableVideoPlayback = isScreenActive,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF42323A),
                                    Color(0xFF2D2328),
                                    Color(0xFF1F191C)
                                )
                            )
                        )
                )
            }
        }

        // Smooth dark gradient scrim ensuring crisp top icons and sharp bottom identity text
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.28f to Color.Transparent,
                        0.55f to Color.Black.copy(alpha = 0.34f),
                        0.86f to Color.Black.copy(alpha = 0.68f),
                        1.0f to Color.Transparent
                    )
                )
        )

        // Clean top navigation & edit controls bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .echoHorizontalCutoutPadding()
                .padding(horizontal = 16.dp.sdp, vertical = 10.dp.sdp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp.sdp)
                    .echoPressScale(backInteraction, 0.92f)
                    .clip(CircleShape)
                    .background(Color(0xFF2D2328).copy(alpha = 0.68f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(
                        interactionSource = backInteraction,
                        indication = null,
                        onClick = onBackClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp.sdp)
                )
            }

            Row(
                modifier = Modifier
                    .echoPressScale(editInteraction, 0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2D2328).copy(alpha = 0.68f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                    .clickable(
                        interactionSource = editInteraction,
                        indication = null,
                        onClick = onEditProfileClick
                    )
                    .padding(horizontal = 15.dp.sdp, vertical = 8.dp.sdp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp.sdp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp.sdp)
                )
                Text(
                    text = "Edit Profile",
                    fontSize = 12.5.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Crisp identity block anchored at bottom of hero scrim
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .echoHorizontalCutoutPadding()
                .padding(horizontal = 20.dp.sdp, vertical = 18.dp.sdp),
            verticalArrangement = Arrangement.spacedBy(6.dp.sdp)
        ) {
            Text(
                text = displayName,
                fontSize = 26.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp.sdp, vertical = 4.dp.sdp)
            ) {
                Text(
                    text = handle,
                    fontSize = 12.sp.ssp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (bio.isNotBlank()) {
                Text(
                    text = bio,
                    fontSize = 13.sp.ssp,
                    lineHeight = 18.sp.ssp,
                    color = Color(0xFFD6CFD3),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileAnalyticsSummaryCard(
    playsCount: Int,
    playlistsCount: Int,
    followingCount: Int,
    cardFill: Color,
    cardBorder: Color,
    dividerColor: Color
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, cardBorder, shape)
            .padding(vertical = 16.dp.sdp, horizontal = 8.dp.sdp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAnalyticsColumn(
            icon = Icons.Rounded.GraphicEq,
            value = playsCount.toString(),
            label = "Plays",
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(42.dp.sdp)
                .background(dividerColor)
        )
        ProfileAnalyticsColumn(
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            value = playlistsCount.toString(),
            label = "Playlists",
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(42.dp.sdp)
                .background(dividerColor)
        )
        ProfileAnalyticsColumn(
            icon = Icons.Rounded.People,
            value = followingCount.toString(),
            label = "Following",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ProfileAnalyticsColumn(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp.sdp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp.sdp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFFADA5A9),
            modifier = Modifier.size(16.dp.sdp)
        )
        Text(
            text = value,
            fontSize = 20.sp.ssp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
        Text(
            text = label,
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFADA5A9),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileTasteAndArtistsCard(
    preferredLanguages: List<String>,
    followedArtists: List<Artist>,
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    onEditTaste: () -> Unit,
    onArtistClick: (Artist) -> Unit
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    val editTasteInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, cardBorder, shape)
            .padding(18.dp.sdp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MUSIC TASTE & TOP PICKS",
                fontSize = 12.sp.ssp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = Color(0xFFADA5A9)
            )
            Box(
                modifier = Modifier
                    .echoPressScale(editTasteInteraction, 0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(variantFill)
                    .border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.3f), RoundedCornerShape(50))
                    .clickable(
                        interactionSource = editTasteInteraction,
                        indication = null,
                        onClick = onEditTaste
                    )
                    .padding(horizontal = 12.dp.sdp, vertical = 5.dp.sdp)
            ) {
                Text(
                    text = "Edit Taste",
                    fontSize = 11.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp.sdp))

        if (preferredLanguages.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp.sdp),
                verticalArrangement = Arrangement.spacedBy(8.dp.sdp),
                modifier = Modifier.fillMaxWidth()
            ) {
                preferredLanguages.forEach { lang ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(variantFill)
                            .border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.25f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
                    ) {
                        Text(
                            text = lang,
                            fontSize = 12.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        } else {
            Text(
                text = "No preferred languages selected yet — tap Edit Taste to personalize.",
                fontSize = 12.sp.ssp,
                color = Color(0xFFADA5A9)
            )
        }

        if (followedArtists.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp.sdp))
            Text(
                text = "Top Artists",
                fontSize = 13.sp.ssp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(10.dp.sdp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp),
                contentPadding = PaddingValues(end = 4.dp.sdp)
            ) {
                items(
                    items = followedArtists.take(12),
                    key = { "profile_artist_${it.id}" },
                    contentType = { "profile_top_artist" }
                ) { artist ->
                    val artistInteraction = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp.sdp)
                            .echoPressScale(artistInteraction, 0.94f)
                            .clickable(
                                interactionSource = artistInteraction,
                                indication = null,
                                onClick = { onArtistClick(artist) }
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp.sdp)
                                .clip(CircleShape)
                                .background(variantFill)
                                .border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            GrapheneCoverMedia(
                                coverUri = artist.photoUri,
                                mediaType = CoverMediaType.IMAGE,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                enableVideoPlayback = false,
                                artistName = artist.name,
                                modifier = Modifier.fillMaxSize(),
                                fallback = {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color(0xFFADA5A9),
                                        modifier = Modifier.size(22.dp.sdp)
                                    )
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp.sdp))
                        Text(
                            text = artist.name,
                            fontSize = 11.5.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD6CFD3),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileMostListenedPreviewCard(
    previewTracks: List<ProfilePreviewTrackItem>,
    currentTrackId: String,
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    dividerColor: Color,
    onTrackClick: (Track) -> Unit,
    onSeeAllMostListened: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    val seeAllInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, cardBorder, shape)
            .padding(horizontal = 18.dp.sdp, vertical = 16.dp.sdp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MOST LISTENED PREVIEW",
                fontSize = 12.sp.ssp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = Color(0xFFADA5A9)
            )
            Text(
                text = "See All",
                fontSize = 12.sp.ssp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .echoPressScale(seeAllInteraction, 0.94f)
                    .clickable(
                        interactionSource = seeAllInteraction,
                        indication = null,
                        onClick = onSeeAllMostListened
                    )
                    .padding(horizontal = 6.dp.sdp, vertical = 2.dp.sdp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp.sdp))

        previewTracks.forEachIndexed { idx, item ->
            val track = item.track
            val isActive = track.id == currentTrackId
            val rowInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .echoPressScale(rowInteraction, 0.98f)
                    .clickable(
                        interactionSource = rowInteraction,
                        indication = null,
                        onClick = { onTrackClick(track) }
                    )
                    .padding(vertical = 8.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp.sdp)
                        .clip(RoundedCornerShape(12.dp.sdp))
                        .background(variantFill)
                        .border(
                            width = 1.dp,
                            color = if (isActive) Color.White.copy(alpha = 0.45f) else Color(0xFFADA5A9).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp.sdp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    GrapheneCoverMedia(
                        coverUri = track.artworkUri,
                        mediaType = detectCoverMediaType(track.artworkUri),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        enableVideoPlayback = false,
                        artistName = track.artist,
                        modifier = Modifier.fillMaxSize(),
                        fallback = {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color(0xFFADA5A9),
                                modifier = Modifier.size(20.dp.sdp)
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.width(12.dp.sdp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 14.sp.ssp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp.sdp))
                    Text(
                        text = track.artist,
                        fontSize = 12.sp.ssp,
                        color = Color(0xFFADA5A9),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (item.playCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp.sdp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(variantFill)
                            .border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp.sdp, vertical = 4.dp.sdp)
                    ) {
                        Text(
                            text = if (item.playCount == 1) "1 play" else "${item.playCount} plays",
                            fontSize = 10.5.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD6CFD3),
                            maxLines = 1
                        )
                    }
                }
            }

            if (idx < previewTracks.lastIndex) {
                HorizontalDivider(color = dividerColor)
            }
        }
    }
}

@Composable
private fun ProfileQuickShortcutsCard(
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    dividerColor: Color,
    onOpenMostListened: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackupSettings: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, cardBorder, shape)
            .padding(vertical = 8.dp.sdp)
    ) {
        Text(
            text = "QUICK ACTIONS",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            color = Color(0xFFADA5A9),
            modifier = Modifier.padding(horizontal = 18.dp.sdp, vertical = 10.dp.sdp)
        )

        ProfileShortcutRow(
            icon = Icons.Rounded.Equalizer,
            title = "Most Listened",
            subtitle = "Your highest played tracks",
            variantFill = variantFill,
            onClick = onOpenMostListened
        )
        HorizontalDivider(color = dividerColor, modifier = Modifier.padding(horizontal = 18.dp.sdp))

        ProfileShortcutRow(
            icon = Icons.Rounded.History,
            title = "Listening History",
            subtitle = "Recently played songs & videos",
            variantFill = variantFill,
            onClick = onOpenHistory
        )
        HorizontalDivider(color = dividerColor, modifier = Modifier.padding(horizontal = 18.dp.sdp))

        ProfileShortcutRow(
            icon = Icons.Rounded.Palette,
            title = "App & Player Customization",
            subtitle = "Theme presets, Frost Blur & Ambient glow",
            variantFill = variantFill,
            onClick = onOpenSettings
        )
        HorizontalDivider(color = dividerColor, modifier = Modifier.padding(horizontal = 18.dp.sdp))

        ProfileShortcutRow(
            icon = Icons.Rounded.Backup,
            title = "Backup & Restore Profile",
            subtitle = "Import or export playlists, preferences & profile",
            variantFill = variantFill,
            onClick = onOpenBackupSettings
        )
    }
}

@Composable
private fun ProfileShortcutRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    variantFill: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .echoPressScale(interaction, 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp.sdp, vertical = 12.dp.sdp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp.sdp)
                .clip(RoundedCornerShape(12.dp.sdp))
                .background(variantFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFFADA5A9),
                modifier = Modifier.size(20.dp.sdp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp.sdp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp.ssp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp.ssp,
                color = Color(0xFFADA5A9),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFFADA5A9),
            modifier = Modifier.size(20.dp.sdp)
        )
    }
}

@Composable
private fun EditProfileBottomSheet(
    initialName: String,
    initialHandle: String,
    initialBio: String,
    heroCoverUri: String?,
    isPreviewActive: Boolean,
    onDismiss: () -> Unit,
    onSaveText: (String, String, String) -> Unit,
    onPickCover: () -> Unit,
    onClearCover: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var handleInput by remember(initialHandle) { mutableStateOf(initialHandle) }
    var bioInput by remember(initialBio) { mutableStateOf(initialBio) }
    val scrollState = rememberScrollState()

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.88f,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp.sdp, vertical = 12.dp.sdp),
            verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit Profile",
                    fontSize = 18.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp.sdp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary
                    )
                }
            }

            // Cover Media Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp.sdp)
                    .clip(RoundedCornerShape(16.dp.sdp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoBorder.copy(alpha = 0.55f), RoundedCornerShape(16.dp.sdp)),
                contentAlignment = Alignment.Center
            ) {
                if (!heroCoverUri.isNullOrBlank()) {
                    GrapheneCoverMedia(
                        coverUri = heroCoverUri,
                        mediaType = detectCoverMediaType(heroCoverUri),
                        contentDescription = "Profile Cover Preview",
                        contentScale = ContentScale.Crop,
                        enableVideoPlayback = isPreviewActive,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp.sdp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(26.dp.sdp)
                        )
                        Text(
                            text = "No custom hero cover selected",
                            fontSize = 11.5.sp.ssp,
                            color = EchoTextSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp.sdp)
            ) {
                ProfileMediaActionChip(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    label = "Change Cover (Image / GIF / Video)",
                    onClick = onPickCover,
                    modifier = Modifier.weight(1f)
                )
                if (!heroCoverUri.isNullOrBlank()) {
                    ProfileMediaActionChip(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Clear",
                        onClick = onClearCover
                    )
                }
            }

            ProfileSheetField(
                label = "Display Name",
                value = nameInput,
                onValueChange = { nameInput = it },
                placeholder = "Graphene User"
            )
            ProfileSheetField(
                label = "Handle",
                value = handleInput,
                onValueChange = { handleInput = it },
                placeholder = "@graphene"
            )
            ProfileSheetField(
                label = "Bio",
                value = bioInput,
                onValueChange = { bioInput = it },
                placeholder = "Music & Spatial Audio Enthusiast",
                singleLine = false,
                maxLines = 3
            )

            Spacer(modifier = Modifier.height(4.dp.sdp))

            val saveInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp.sdp)
                    .echoPressScale(saveInteraction, 0.98f)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable(
                        interactionSource = saveInteraction,
                        indication = null,
                        onClick = { onSaveText(nameInput, handleInput, bioInput) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save Profile",
                    fontSize = 14.5.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF2D2328)
                )
            }
        }
    }
}

@Composable
private fun ProfileSheetField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    maxLines: Int = 1
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp.sdp)) {
        Text(
            text = label,
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Bold,
            color = EchoTextSecondary
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp.sdp))
                .background(EchoSurfaceVariant)
                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp.sdp))
                .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 14.sp.ssp,
                    color = EchoTextSecondary.copy(alpha = 0.6f)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = TextStyle(
                    color = EchoTextPrimary,
                    fontSize = 14.sp.ssp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ProfileMediaActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .echoPressScale(interaction, 0.96f)
            .clip(RoundedCornerShape(12.dp.sdp))
            .background(EchoSurfaceVariant)
            .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp.sdp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EchoTextPrimary,
            modifier = Modifier.size(16.dp.sdp)
        )
        Spacer(modifier = Modifier.width(6.dp.sdp))
        Text(
            text = label,
            fontSize = 12.sp.ssp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private val profileMediaSaveScope = CoroutineScope(SupervisorJob() + echoIoDispatcher)

private fun launchProfileMediaPicker(
    category: String,
    previousPath: String,
    onSaved: (String) -> Unit
) {
    PlatformImagePicker.pickCoverMedia { media, _ ->
        val picked = media ?: return@pickCoverMedia
        profileMediaSaveScope.launch {
            runCatching {
                val savedPath = withContext(echoIoDispatcher) {
                    when {
                        picked.stagedFilePath != null -> {
                            val path = PlatformStorage.copyCustomCoverFromFile(
                                category = category,
                                entityId = category,
                                sourcePath = picked.stagedFilePath,
                                extension = picked.extension,
                                previousCoverPath = previousPath
                            ) ?: return@withContext null
                            ArtworkCache.loadArtwork(path)
                            path
                        }
                        picked.bytes != null -> {
                            val bytes = picked.bytes
                            val isGif = picked.mediaType == CoverMediaType.GIF || isGifCoverBytes(bytes)
                            val isVideo = picked.mediaType == CoverMediaType.VIDEO
                            if (!isGif && !isVideo && !ArtworkCache.isValidImageBytes(bytes)) {
                                return@withContext null
                            }
                            val decoded = if (!isVideo) ArtworkImageDecoder.decode(bytes) else null
                            if (decoded == null && !isGif && !isVideo) return@withContext null
                            val path = PlatformStorage.saveCustomCoverBytes(
                                category = category,
                                entityId = category,
                                bytes = bytes,
                                extension = picked.extension,
                                previousCoverPath = previousPath
                            ) ?: return@withContext null
                            ArtworkCache.loadArtwork(path)
                            path
                        }
                        else -> null
                    }
                }
                if (!savedPath.isNullOrBlank()) {
                    onSaved(savedPath)
                }
            }
        }
    }
}
