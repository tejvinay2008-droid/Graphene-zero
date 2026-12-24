package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.image.PREVIEW_URI_LOSSLESS_AUDIO_GIF
import com.echo.musicplayer.ui.image.PREVIEW_URI_SPATIAL_AUDIO_GIF
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings

/**
 * Mobile-Friendly Graphic Equalizer Bottom Sheet.
 * Displays:
 * 1. Responsive 5-band Equalizer Graph matching the Home screen style (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz)
 * 2. 5 Sound Presets: Electronic, Bass Boost, Rock, Vocal, Flat
 * 3. Individual sliders for precision dB adjustment (-12dB to +12dB)
 */
@Composable
fun EqualizerDialog(
    currentPreset: String = "Electronic",
    onSelectPreset: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val presets = com.echo.musicplayer.audiofx.EchoEqualizerPresets.names
    val frequencyLabels = listOf("60HZ", "230HZ", "910HZ", "3.6KHZ", "14KHZ")

    LaunchedEffect(Unit) {
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.restorePersistedSettings()
    }

    val prefs = remember { EchoPreferencesManager.instance }
    val selectedPreset by com.echo.musicplayer.audiofx.PlatformAudioEffectManager.activePreset.collectAsState()
    val bandLevels by com.echo.musicplayer.audiofx.PlatformAudioEffectManager.bandLevels.collectAsState()
    val eightDAudioEnabled by prefs.eightDAudioEnabled.collectAsState()
    val losslessAudioEnabled by prefs.losslessAudioEnabled.collectAsState()

    val updatePreset = { preset: String ->
        onSelectPreset(preset)
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.selectPreset(preset)
    }

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.82f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = LocalEchoStrings.current.graphicEqualizer,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "5-band DSP Sound Profile • $selectedPreset",
                            fontSize = 11.5.sp,
                            color = EchoTextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 1. Interactive Equalizer Frequency Graph (image_e8bc9f.png style, finger-draggable nodes & live preset curves)
            EchoInteractiveEqualizerGraph(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Preset Selector Pills
            Text(
                text = LocalEchoStrings.current.dspPresets,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = selectedPreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.5f))
                            .border(
                                1.dp,
                                if (isSelected) EchoTextPrimary else EchoBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { updatePreset(preset) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset,
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else EchoTextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // 3. Frequency Sliders (-12dB to +12dB)
            Text(
                text = LocalEchoStrings.current.fineTuneBands,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            frequencyLabels.forEachIndexed { index, label ->
                val levelValue = bandLevels.getOrElse(index) { 0f }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary,
                        modifier = Modifier.width(52.dp)
                    )

                    Slider(
                        value = levelValue,
                        onValueChange = {
                            com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setBandGain(index, it)
                        },
                        valueRange = -12f..12f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = EchoTextPrimary,
                            inactiveTrackColor = Color(0xFF382E33)
                        )
                    )

                    val dbVal = kotlin.math.round(levelValue).toInt()
                    Text(
                        text = if (dbVal > 0) "+${dbVal}dB" else "${dbVal}dB",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextSecondary,
                        modifier = Modifier.width(42.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // 4. Spatial & Surround Audio DSP Preview Cards (Real-time PCM processors inside Media3 AudioSink)
            Text(
                text = "SPATIAL & SURROUND DSP",
                fontSize = 11.sp.ssp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(8.dp.sdp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
            ) {
                SpatialDspPreviewCard(
                    title = "Spatial Audio",
                    subtitle = "360° orbit & room depth",
                    coverUri = PREVIEW_URI_SPATIAL_AUDIO_GIF,
                    mediaType = CoverMediaType.GIF,
                    isEnabled = eightDAudioEnabled,
                    onClick = { prefs.toggleEightDAudio() },
                    modifier = Modifier.weight(1f)
                )

                SpatialDspPreviewCard(
                    title = "Lossless Audio",
                    subtitle = "High-clarity bit-perfect PCM",
                    coverUri = PREVIEW_URI_LOSSLESS_AUDIO_GIF,
                    mediaType = CoverMediaType.GIF,
                    isEnabled = losslessAudioEnabled,
                    onClick = { prefs.toggleLosslessAudio() },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Apply & Persist Action
            Button(
                onClick = {
                    com.echo.musicplayer.audiofx.PlatformAudioEffectManager.applySoundProfile()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EchoSurfaceVariant)
            ) {
                Text(
                    text = LocalEchoStrings.current.applySoundProfile,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SpatialDspPreviewCard(
    title: String,
    subtitle: String,
    coverUri: String,
    mediaType: CoverMediaType,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(14.dp.sdp)
    val previewShape = RoundedCornerShape(10.dp.sdp)
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(if (isEnabled) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.62f))
            .border(
                width = if (isEnabled) 2.dp.sdp else 1.dp,
                color = if (isEnabled) Color.White else EchoBorder.copy(alpha = 0.72f),
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(7.dp.sdp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .clip(previewShape)
                .background(Color(0xFF171316)),
            contentAlignment = Alignment.Center
        ) {
            GrapheneCoverMedia(
                coverUri = coverUri,
                mediaType = mediaType,
                modifier = Modifier.fillMaxSize(),
                contentDescription = "$title preview",
                contentScale = ContentScale.Crop,
                enableVideoPlayback = true,
                fallback = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF2D2328), Color(0xFF382E33))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SurroundSound,
                            contentDescription = null,
                            tint = Color(0xFFADA5A9),
                            modifier = Modifier.size(28.dp.sdp)
                        )
                    }
                }
            )

            if (isEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp.sdp)
                        .size(18.dp.sdp)
                        .clip(CircleShape)
                        .background(Color(0xFFEFEEED))
                        .border(1.dp, Color(0xFF2D2328), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "$title Active",
                        tint = Color(0xFF2D2328),
                        modifier = Modifier.size(12.dp.sdp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp.sdp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp.sdp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 12.sp.ssp,
                fontWeight = if (isEnabled) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isEnabled) Color.White else EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp.sdp))
            Text(
                text = if (isEnabled) "ON" else "OFF",
                fontSize = 9.5.sp.ssp,
                fontWeight = FontWeight.Black,
                color = if (isEnabled) Color.White else EchoTextSecondary
            )
        }

        Text(
            text = subtitle,
            fontSize = 9.5.sp.ssp,
            color = EchoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp.sdp)
        )
    }
}
