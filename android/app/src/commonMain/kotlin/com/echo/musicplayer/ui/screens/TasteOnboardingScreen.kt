package com.echo.musicplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private data class MusicLanguageOption(
    val id: String,
    val title: String,
    val nativeSubtitle: String
)

private val DEFAULT_LANGUAGE_OPTIONS = listOf(
    MusicLanguageOption("English", "English", "Global & Pop"),
    MusicLanguageOption("Hindi", "Hindi", "हिन्दी"),
    MusicLanguageOption("Telugu", "Telugu", "తెలుగు"),
    MusicLanguageOption("Tamil", "Tamil", "தமிழ்"),
    MusicLanguageOption("Punjabi", "Punjabi", "ਪੰਜਾਬੀ"),
    MusicLanguageOption("Korean", "Korean (K-Pop)", "한국어"),
    MusicLanguageOption("Spanish", "Spanish", "Español"),
    MusicLanguageOption("Japanese", "Japanese", "日本語"),
    MusicLanguageOption("Instrumental", "Instrumental", "Lo-Fi & Ambient")
)

private fun fallbackDefaultArtistSeeds(languages: List<String>): List<OnlineArtist> {
    val byLang = mapOf(
        "English" to listOf("The Weeknd", "Taylor Swift", "Billie Eilish", "Kendrick Lamar", "Drake", "Arctic Monkeys"),
        "Hindi" to listOf("Arijit Singh", "A.R. Rahman", "Pritam", "Shreya Ghoshal", "Atif Aslam", "Anuv Jain"),
        "Telugu" to listOf("Anirudh Ravichander", "Sid Sriram", "Devi Sri Prasad", "Thaman S", "Armaan Malik"),
        "Tamil" to listOf("Anirudh Ravichander", "A.R. Rahman", "Yuvan Shankar Raja", "Harris Jayaraj", "Sid Sriram"),
        "Punjabi" to listOf("Diljit Dosanjh", "AP Dhillon", "Sidhu Moose Wala", "Karan Aujla", "Shubh"),
        "Korean" to listOf("BTS", "BLACKPINK", "NewJeans", "Stray Kids", "IU", "Jungkook"),
        "Spanish" to listOf("Bad Bunny", "Karol G", "Shakira", "Feid", "Peso Pluma"),
        "Japanese" to listOf("YOASOBI", "Kenshi Yonezu", "Ado", "Fujii Kaze", "LiSA"),
        "Instrumental" to listOf("Hans Zimmer", "Ludwig Goransson", "Joep Beving", "Nujabes", "Yiruma")
    )
    val names = linkedSetOf<String>()
    for (lang in languages) {
        byLang[lang]?.forEach { names.add(it) }
    }
    if (names.isEmpty()) {
        listOf(
            "The Weeknd", "Arijit Singh", "Anirudh Ravichander", "Billie Eilish",
            "Diljit Dosanjh", "BTS", "Bad Bunny", "Taylor Swift", "YOASOBI",
            "Kendrick Lamar", "A.R. Rahman", "NewJeans"
        ).forEach { names.add(it) }
    }
    return names.take(18).map { name ->
        OnlineArtist(
            id = "seed_${name.lowercase().replace(Regex("""[^a-z0-9]+"""), "_")}",
            provider = ProviderSource.YOUTUBE_MUSIC,
            name = name
        )
    }
}

private fun artistSelectionKey(artist: OnlineArtist): String =
    artist.name.trim().lowercase().ifEmpty { artist.id }

@Composable
fun TasteOnboardingScreen(
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { EchoPreferencesManager.instance }

    var currentStep by remember { mutableIntStateOf(1) }
    val selectedLanguages = remember {
        mutableStateListOf<String>().apply {
            addAll(prefs.preferredMusicLanguages.value)
        }
    }
    val selectedArtists = remember { mutableStateMapOf<String, OnlineArtist>() }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<OnlineArtist>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var defaultArtists by remember {
        mutableStateOf(fallbackDefaultArtistSeeds(selectedLanguages.toList()))
    }
    var isLoadingDefaultArtists by remember { mutableStateOf(false) }

    // Ordered dynamic sections of "More like [Artist]" -> 2-3 similar artists appended on tap
    val similarArtistSections = remember { mutableStateListOf<Pair<String, List<OnlineArtist>>>() }
    val fetchedSimilarForKeys = remember { mutableSetOf<String>() }

    var isFinalizing by remember { mutableStateOf(false) }
    var finalizingMessage by remember { mutableStateOf("Tuning your Home feed...") }

    EchoBackHandler(enabled = true) {
        if (!isFinalizing && currentStep == 2) {
            currentStep = 1
        }
    }

    // Load Step 2 default artists tuned to Step 1 selected languages whenever entering Step 2
    LaunchedEffect(currentStep, selectedLanguages.toList()) {
        if (currentStep != 2) return@LaunchedEffect
        val langs = selectedLanguages.toList()
        val bridge = GrapheneServices.tasteOnboardingBridge
        if (bridge == null) {
            defaultArtists = fallbackDefaultArtistSeeds(langs)
            return@LaunchedEffect
        }
        isLoadingDefaultArtists = true
        val resolved = withTimeoutOrNull(9_000L) {
            runCatching { bridge.loadDefaultArtistsForLanguages(langs, limit = 18) }.getOrNull()
        }.orEmpty()
        if (resolved.isNotEmpty()) {
            defaultArtists = resolved
        } else {
            defaultArtists = fallbackDefaultArtistSeeds(langs)
        }
        isLoadingDefaultArtists = false
    }

    // Debounced live artist search via YouTubeMusicCatalogProvider (Artist filter)
    LaunchedEffect(searchQuery) {
        val clean = searchQuery.trim()
        if (clean.isEmpty()) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(320L)
        val bridge = GrapheneServices.tasteOnboardingBridge
        val hits = if (bridge != null) {
            withTimeoutOrNull(6_000L) {
                runCatching { bridge.searchArtists(clean, limit = 18) }.getOrNull()
            }.orEmpty()
        } else {
            emptyList()
        }
        searchResults = hits
        isSearching = false
    }

    val triggerSkip: () -> Unit = {
        if (!isFinalizing) {
            isFinalizing = true
            finalizingMessage = "Preparing trending mixes..."
            coroutineScope.launch {
                val bridge = GrapheneServices.tasteOnboardingBridge
                if (bridge != null) {
                    withTimeoutOrNull(8_000L) {
                        runCatching { bridge.seedTrendingFallback() }
                    }
                } else {
                    prefs.setHasCompletedTasteOnboarding(true)
                }
                isFinalizing = false
                onCompleted()
            }
        }
    }

    val triggerFinishWithSelections: () -> Unit = {
        if (!isFinalizing && selectedArtists.size >= 3) {
            isFinalizing = true
            finalizingMessage = "Tuning your Home feed..."
            val picked = selectedArtists.values.toList()
            val langs = selectedLanguages.toList()
            coroutineScope.launch {
                val bridge = GrapheneServices.tasteOnboardingBridge
                if (bridge != null) {
                    withTimeoutOrNull(12_000L) {
                        runCatching { bridge.seedFromOnboarding(picked, langs) }
                    }
                } else {
                    prefs.setTasteOnboardingSelections(langs, picked.map { it.name })
                }
                isFinalizing = false
                onCompleted()
            }
        }
    }

    val onArtistTapped: (OnlineArtist) -> Unit = { artist ->
        val key = artistSelectionKey(artist)
        val wasSelected = selectedArtists.containsKey(key)
        if (wasSelected) {
            selectedArtists.remove(key)
        } else {
            selectedArtists[key] = artist
            if (fetchedSimilarForKeys.add(key)) {
                val bridge = GrapheneServices.tasteOnboardingBridge
                if (bridge != null) {
                    coroutineScope.launch {
                        val similar = withTimeoutOrNull(5_500L) {
                            runCatching { bridge.findSimilarArtists(artist, limit = 3) }.getOrNull()
                        }.orEmpty()
                        val knownKeys = (defaultArtists.map(::artistSelectionKey) +
                            similarArtistSections.flatMap { sec -> sec.second.map(::artistSelectionKey) } +
                            key).toSet()
                        val freshSimilar = similar
                            .filter { artistSelectionKey(it) !in knownKeys }
                            .distinctBy(::artistSelectionKey)
                            .take(3)
                        if (freshSimilar.isNotEmpty()) {
                            similarArtistSections.add(0, artist.name to freshSimilar)
                        }
                    }
                }
            }
        }
    }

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
        if (isFinalizing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(echoScreenBackgroundColor()),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp.sdp),
                    modifier = Modifier.padding(horizontal = 32.dp.sdp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        trackColor = Color(0xFF2D2328),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(42.dp.sdp)
                    )
                    Text(
                        text = finalizingMessage,
                        fontSize = 18.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Building your personalized mixes & Home shelves",
                        fontSize = 13.sp.ssp,
                        color = Color(0xFFADA5A9),
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Box
        }

        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(180, easing = FastOutSlowInEasing))
            },
            modifier = Modifier.fillMaxSize(),
            label = "TasteOnboardingStepTransition"
        ) { step ->
            if (step == 1) {
                LanguagePickerStep(
                    selectedLanguages = selectedLanguages,
                    onToggleLanguage = { langId ->
                        if (selectedLanguages.contains(langId)) {
                            selectedLanguages.remove(langId)
                        } else {
                            selectedLanguages.add(langId)
                        }
                    },
                    onSkip = triggerSkip,
                    onNext = { currentStep = 2 }
                )
            } else {
                val baseList = if (searchQuery.trim().isNotEmpty()) searchResults else defaultArtists
                val mergedSections = if (searchQuery.trim().isEmpty()) {
                    similarArtistSections.toList()
                } else {
                    emptyList()
                }
                ArtistPickerStep(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    isSearching = isSearching || (searchQuery.isBlank() && isLoadingDefaultArtists),
                    baseArtists = baseList,
                    similarSections = mergedSections,
                    selectedArtists = selectedArtists,
                    onArtistClick = onArtistTapped,
                    onBack = { currentStep = 1 },
                    onSkip = triggerSkip,
                    onDone = triggerFinishWithSelections
                )
            }
        }
    }
}

@Composable
private fun LanguagePickerStep(
    selectedLanguages: List<String>,
    onToggleLanguage: (String) -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .echoHorizontalCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp.sdp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp.sdp, bottom = 8.dp.sdp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STEP 1 OF 2",
                    fontSize = 11.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFFADA5A9)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSkip
                        )
                        .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
                ) {
                    Text(
                        text = "Skip",
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFADA5A9)
                    )
                }
            }

            Text(
                text = "What music do you like?",
                fontSize = 26.sp.ssp,
                fontWeight = FontWeight.Black,
                lineHeight = 31.sp.ssp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp.sdp))
            Text(
                text = "Pick one or more languages to tune your mixes.",
                fontSize = 14.sp.ssp,
                color = Color(0xFFADA5A9)
            )
            Spacer(modifier = Modifier.height(18.dp.sdp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp),
                verticalArrangement = Arrangement.spacedBy(12.dp.sdp),
                contentPadding = PaddingValues(bottom = 116.dp.sdp),
                modifier = Modifier.weight(1f)
            ) {
                items(
                    items = DEFAULT_LANGUAGE_OPTIONS,
                    key = { it.id }
                ) { option ->
                    val isSelected = selectedLanguages.contains(option.id)
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val tapScale by animateFloatAsState(
                        targetValue = if (pressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                        label = "LangCardScale"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp.sdp)
                            .graphicsLayer {
                                scaleX = tapScale
                                scaleY = tapScale
                            }
                            .clip(RoundedCornerShape(16.dp.sdp))
                            .background(if (isSelected) Color(0xFF382E33) else Color(0xFF2D2328))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color.White else Color(0xFFADA5A9).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(16.dp.sdp)
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onToggleLanguage(option.id) }
                            )
                            .padding(horizontal = 14.dp.sdp, vertical = 12.dp.sdp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart),
                            verticalArrangement = Arrangement.spacedBy(2.dp.sdp)
                        ) {
                            Text(
                                text = option.title,
                                fontSize = 16.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = option.nativeSubtitle,
                                fontSize = 12.sp.ssp,
                                color = Color(0xFFADA5A9),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(22.dp.sdp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF2D2328),
                                    modifier = Modifier.size(14.dp.sdp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom gradient scrim + sticky Next pill CTA
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            echoScreenBackgroundColor().copy(alpha = 0.92f),
                            echoScreenBackgroundColor()
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp.sdp, vertical = 18.dp.sdp),
            contentAlignment = Alignment.Center
        ) {
            val nextLabel = if (selectedLanguages.isEmpty()) "Next" else "Next (${selectedLanguages.size})"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp.sdp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onNext
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = nextLabel,
                    fontSize = 15.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF2D2328)
                )
            }
        }
    }
}

@Composable
private fun ArtistPickerStep(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isSearching: Boolean,
    baseArtists: List<OnlineArtist>,
    similarSections: List<Pair<String, List<OnlineArtist>>>,
    selectedArtists: Map<String, OnlineArtist>,
    onArtistClick: (OnlineArtist) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit
) {
    val selectedCount = selectedArtists.size
    val canFinish = selectedCount >= 3

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .echoHorizontalCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp.sdp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp.sdp, bottom = 6.dp.sdp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp.sdp)
                        .clip(CircleShape)
                        .background(Color(0xFF2D2328))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp.sdp)
                    )
                }

                Text(
                    text = "STEP 2 OF 2",
                    fontSize = 11.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFFADA5A9)
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSkip
                        )
                        .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
                ) {
                    Text(
                        text = "Skip",
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFADA5A9)
                    )
                }
            }

            Text(
                text = "Choose 3 or more artists you like.",
                fontSize = 24.sp.ssp,
                fontWeight = FontWeight.Black,
                lineHeight = 29.sp.ssp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(12.dp.sdp))

            // Compact Search Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp.sdp)
                    .clip(RoundedCornerShape(12.dp.sdp))
                    .background(Color(0xFF2D2328))
                    .border(
                        width = 1.dp,
                        color = Color(0xFFADA5A9).copy(alpha = 0.25f),
                        shape = RoundedCornerShape(12.dp.sdp)
                    )
                    .padding(horizontal = 12.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color(0xFFADA5A9),
                    modifier = Modifier.size(18.dp.sdp)
                )
                Spacer(modifier = Modifier.width(8.dp.sdp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search artists...",
                            fontSize = 14.sp.ssp,
                            color = Color(0xFFADA5A9)
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 14.sp.ssp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isSearching) {
                    CircularProgressIndicator(
                        color = Color(0xFFADA5A9),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp.sdp)
                    )
                } else if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = Color(0xFFADA5A9),
                        modifier = Modifier
                            .size(18.dp.sdp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSearchQueryChange("") }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp.sdp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp),
                verticalArrangement = Arrangement.spacedBy(16.dp.sdp),
                contentPadding = PaddingValues(bottom = 120.dp.sdp),
                modifier = Modifier.weight(1f)
            ) {
                if (similarSections.isNotEmpty()) {
                    similarSections.forEach { (sourceArtistName, similarList) ->
                        item(
                            key = "similar_header_$sourceArtistName",
                            span = { GridItemSpan(3) }
                        ) {
                            Text(
                                text = "More like $sourceArtistName",
                                fontSize = 13.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFADA5A9),
                                modifier = Modifier.padding(top = 4.dp.sdp, bottom = 2.dp.sdp)
                            )
                        }
                        items(
                            items = similarList,
                            key = { "sim_${sourceArtistName}_${it.id}_${it.name}" }
                        ) { artist ->
                            ArtistCircleGridCell(
                                artist = artist,
                                isSelected = selectedArtists.containsKey(artistSelectionKey(artist)),
                                onClick = { onArtistClick(artist) }
                            )
                        }
                    }

                    if (baseArtists.isNotEmpty()) {
                        item(
                            key = "base_artists_header",
                            span = { GridItemSpan(3) }
                        ) {
                            Text(
                                text = "Popular artists",
                                fontSize = 13.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFADA5A9),
                                modifier = Modifier.padding(top = 6.dp.sdp, bottom = 2.dp.sdp)
                            )
                        }
                    }
                }

                items(
                    items = baseArtists,
                    key = { "base_${it.id}_${it.name}" }
                ) { artist ->
                    ArtistCircleGridCell(
                        artist = artist,
                        isSelected = selectedArtists.containsKey(artistSelectionKey(artist)),
                        onClick = { onArtistClick(artist) }
                    )
                }
            }
        }

        // Sticky bottom CTA pill ("Pick 3 artists" / "Pick N more" -> white "Done")
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            echoScreenBackgroundColor().copy(alpha = 0.94f),
                            echoScreenBackgroundColor()
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp.sdp, vertical = 18.dp.sdp),
            contentAlignment = Alignment.Center
        ) {
            val remaining = (3 - selectedCount).coerceAtLeast(0)
            val ctaText = when {
                selectedCount == 0 -> "Pick 3 artists"
                remaining > 0 -> "Pick $remaining more"
                else -> "Done"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp.sdp)
                    .clip(RoundedCornerShape(50))
                    .background(if (canFinish) Color.White else Color(0xFF382E33))
                    .border(
                        width = if (canFinish) 0.dp else 1.dp,
                        color = if (canFinish) Color.Transparent else Color(0xFFADA5A9).copy(alpha = 0.25f),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = canFinish,
                        onClick = onDone
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ctaText,
                    fontSize = 15.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = if (canFinish) Color(0xFF2D2328) else Color(0xFFADA5A9)
                )
            }
        }
    }
}

@Composable
private fun ArtistCircleGridCell(
    artist: OnlineArtist,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "ArtistAvatarTapScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp.sdp)
                .aspectRatio(1f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color(0xFF2D2328))
                    .then(
                        if (isSelected) {
                            Modifier.border(2.5.dp, Color.White, CircleShape)
                        } else {
                            Modifier.border(1.dp, Color(0xFFADA5A9).copy(alpha = 0.2f), CircleShape)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                GrapheneCoverMedia(
                    coverUri = artist.artworkUrl.orEmpty(),
                    mediaType = CoverMediaType.IMAGE,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    enableVideoPlayback = false,
                    artistName = artist.name,
                    targetSizePx = ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX,
                    modifier = Modifier.fillMaxSize(),
                    fallback = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF382E33)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color(0xFFADA5A9),
                                modifier = Modifier.size(28.dp.sdp)
                            )
                        }
                    }
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.7f),
                exit = fadeOut(tween(110)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp.sdp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp.sdp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, Color(0xFF2D2328), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF2D2328),
                        modifier = Modifier.size(14.dp.sdp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp.sdp))
        Text(
            text = artist.name,
            fontSize = 12.sp.ssp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) Color.White else Color(0xFFADA5A9).copy(alpha = 0.95f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp.ssp,
            modifier = Modifier.padding(horizontal = 2.dp.sdp)
        )
    }
}
