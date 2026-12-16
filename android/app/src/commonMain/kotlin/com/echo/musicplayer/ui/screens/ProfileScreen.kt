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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.SongListItem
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    currentTrack: Track,
    isScreenActive: Boolean = true,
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

    val effectiveTracksPlayed = remember(totalPlayCount, history.size, tracks.size) {
        totalPlayCount.coerceAtLeast(history.size)
    }
    val topTracks = remember(mostListenedEntries, history, tracks) {
        val ranked = mostListenedEntries.map { it.track }.ifEmpty {
            history.map { it.track }.ifEmpty { tracks }
        }
        ranked.distinctBy { it.id }.take(5)
    }

    var showEditProfileSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showEditProfileSheet) {
        onEditSheetVisibilityChanged(showEditProfileSheet)
    }
    DisposableEffect(Unit) {
        onDispose { onEditSheetVisibilityChanged(false) }
    }

    val cardFill = glassSurface.resolveSurfaceColor(EchoSurface)
    val variantFill = glassSurface.resolveVariantColor(EchoSurfaceVariant)
    val cardBorder = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.55f))
    val useGlassStroke = glassSurface.isTranslucentShell

    val listState = rememberEchoLazyListState(
        scrollKey = "user_profile_screen",
        itemCount = 4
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

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = miniBarPadding + navBottomPadding + 28.dp.sdp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp.sdp)
        ) {
            // 1. Flush-Top Full-Bleed Playlist-Style Hero Cover (No grid, downward fade into page backdrop)
            item(key = "profile_hero_card", contentType = "profile_hero") {
                ProfileHeroIdentityCard(
                    displayName = displayName,
                    handle = userHandle,
                    bio = userBio,
                    heroCoverUri = bannerUri?.takeIf { it.isNotBlank() } ?: avatarUri?.takeIf { it.isNotBlank() },
                    fallbackTrackArtworkUri = topTracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri
                        ?: currentTrack.takeIf { it.id != "none" && it.artworkUri.isNotBlank() }?.artworkUri,
                    cardFill = cardFill,
                    isScreenActive = isScreenActive && !showEditProfileSheet,
                    onEditProfileClick = { showEditProfileSheet = true }
                )
            }

            // 2. Listening Activity & Library Stats Row (3-Column Equal Stat Tiles, 16.sdp corners)
            item(key = "profile_stats_row", contentType = "profile_stats") {
                Row(
                    modifier = horizontalItemPadding,
                    horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
                ) {
                    ProfileStatTile(
                        value = effectiveTracksPlayed.toString(),
                        label = "Tracks Played",
                        tileFill = cardFill,
                        tileBorder = cardBorder,
                        useStrongStroke = useGlassStroke,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatTile(
                        value = playlists.size.toString(),
                        label = "Playlists",
                        tileFill = cardFill,
                        tileBorder = cardBorder,
                        useStrongStroke = useGlassStroke,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatTile(
                        value = followedArtists.size.toString(),
                        label = "Following",
                        tileFill = cardFill,
                        tileBorder = cardBorder,
                        useStrongStroke = useGlassStroke,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Music Taste & Top Picks Card (22.sdp corners)
            item(key = "profile_taste_card", contentType = "profile_taste") {
                Box(modifier = horizontalItemPadding) {
                    ProfileTasteAndTopPicksCard(
                        preferredLanguages = preferredLanguages,
                        followedArtists = followedArtists,
                        topTracks = topTracks,
                        currentTrackId = currentTrack.id,
                        cardFill = cardFill,
                        variantFill = variantFill,
                        cardBorder = cardBorder,
                        dividerColor = glassSurface.dividerColor,
                        onEditTaste = onEditTaste,
                        onArtistClick = onOpenArtist,
                        onTrackClick = { clicked ->
                            GrapheneServices.activePlaybackController().playTrack(
                                clicked.toTrackItem(),
                                topTracks.map { it.toTrackItem() }
                            )
                            onOpenNowPlaying()
                        },
                        onSeeAllMostListened = onOpenMostListened
                    )
                }
            }

            // 4. Quick Shortcuts Card (22.sdp corners)
            item(key = "profile_shortcuts_card", contentType = "profile_shortcuts") {
                Box(modifier = horizontalItemPadding) {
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

        if (showEditProfileSheet) {
            EditProfileBottomSheet(
                initialName = displayName,
                initialHandle = userHandle,
                initialBio = userBio,
                heroCoverUri = bannerUri?.takeIf { it.isNotBlank() } ?: avatarUri?.takeIf { it.isNotBlank() },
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
    }
}

@Composable
private fun ProfileHeroIdentityCard(
    displayName: String,
    handle: String,
    bio: String,
    heroCoverUri: String?,
    fallbackTrackArtworkUri: String?,
    cardFill: Color,
    isScreenActive: Boolean,
    onEditProfileClick: () -> Unit
) {
    val resolvedHeroUri = heroCoverUri?.takeIf { it.isNotBlank() }
        ?: fallbackTrackArtworkUri?.takeIf { it.isNotBlank() }

    val editInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp.sdp)
    ) {
        // Flush-top full-bleed cover media (photo / GIF / muted looping video) with seamless bottom fade
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White,
                            0.44f to Color.White,
                            0.80f to Color.White.copy(alpha = 0.28f),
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
                                    Color(0xFF3B2C35),
                                    Color(0xFF2D2328),
                                    Color(0xFF1F191C)
                                )
                            )
                        )
                )
            }
        }

        // Subtle legibility scrim behind top header & centered text (fades cleanly to transparent at bottom edge)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.34f),
                        0.32f to Color.Transparent,
                        0.66f to Color.Black.copy(alpha = 0.48f),
                        0.92f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Transparent
                    )
                )
        )

        // Centered identity overlay positioned in the lower fade (matches Favorite playlist hero)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .echoHorizontalCutoutPadding()
                .padding(horizontal = 24.dp.sdp, vertical = 18.dp.sdp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = displayName,
                fontSize = 28.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(3.dp.sdp))

            Text(
                text = handle,
                fontSize = 13.5.sp.ssp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFD0C9CC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            if (bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(5.dp.sdp))
                Text(
                    text = bio,
                    fontSize = 12.5.sp.ssp,
                    color = Color(0xFFADA5A9),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp.sdp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp.sdp))

            Row(
                modifier = Modifier
                    .echoPressScale(editInteraction, 0.96f)
                    .clip(RoundedCornerShape(50))
                    .background(cardFill)
                    .border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.32f), RoundedCornerShape(50))
                    .clickable(
                        interactionSource = editInteraction,
                        indication = null,
                        onClick = onEditProfileClick
                    )
                    .padding(horizontal = 18.dp.sdp, vertical = 9.dp.sdp),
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
    }
}

@Composable
private fun ProfileStatTile(
    value: String,
    label: String,
    tileFill: Color,
    tileBorder: Color,
    useStrongStroke: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp.sdp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(tileFill)
            .border(
                width = 1.dp,
                color = if (useStrongStroke) tileBorder else EchoBorder.copy(alpha = 0.55f),
                shape = shape
            )
            .padding(horizontal = 10.dp.sdp, vertical = 14.dp.sdp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            fontSize = 20.sp.ssp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp.sdp))
        Text(
            text = label,
            fontSize = 11.sp.ssp,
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
private fun ProfileTasteAndTopPicksCard(
    preferredLanguages: List<String>,
    followedArtists: List<Artist>,
    topTracks: List<Track>,
    currentTrackId: String,
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    dividerColor: Color,
    onEditTaste: () -> Unit,
    onArtistClick: (Artist) -> Unit,
    onTrackClick: (Track) -> Unit,
    onSeeAllMostListened: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp.sdp)
    val editTasteInteraction = remember { MutableInteractionSource() }
    val seeAllInteraction = remember { MutableInteractionSource() }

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

        // Preferred Languages Pills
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
                color = Color(0xFF8F878B)
            )
        }

        // Top Followed Artists Horizontal Row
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
                                .size(60.dp.sdp)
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
                        Spacer(modifier = Modifier.height(5.dp.sdp))
                        Text(
                            text = artist.name,
                            fontSize = 11.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFADA5A9),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Top Most Listened Tracks
        if (topTracks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp.sdp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Top Most Listened",
                    fontSize = 13.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "See All",
                    fontSize = 12.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFADA5A9),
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
            Spacer(modifier = Modifier.height(8.dp.sdp))
            topTracks.forEachIndexed { idx, track ->
                SongListItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    onClick = { onTrackClick(track) },
                    showDivider = idx < topTracks.lastIndex,
                    dividerColor = dividerColor,
                    titleColor = Color.White,
                    subtitleColor = Color(0xFFADA5A9),
                    controlTint = Color(0xFFADA5A9)
                )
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
            text = "QUICK SHORTCUTS",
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
                color = Color(0xFF8F878B),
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
        maxHeightFraction = 0.86f,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit Profile",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary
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
                placeholder = "Music & Spatial Audio Enthusiast"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileMediaActionChip(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    label = if (heroCoverUri.isNullOrBlank()) "Pick Cover (Image / GIF / Video)" else "Change Cover Media",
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

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSaveText(nameInput, handleInput, bioInput) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save Profile",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF2D2328)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ProfileSheetField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = EchoTextSecondary
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(EchoSurfaceVariant)
                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 14.sp,
                    color = EchoTextSecondary.copy(alpha = 0.6f)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = EchoTextPrimary,
                    fontSize = 14.sp,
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(EchoSurfaceVariant)
            .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EchoTextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextPrimary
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
