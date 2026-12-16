package com.echo.musicplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ui.theme.EchoBorderSubtle

@Composable
fun AlbumArtwork(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    showVinylGrooves: Boolean = false,
    showBorder: Boolean = true,
    label: String? = null
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(primaryColor, secondaryColor, Color(0xFF0F0D13)),
                    start = Offset(0f, 0f),
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                )
            )
            .then(
                if (showBorder) Modifier.border(1.dp, EchoBorderSubtle, RoundedCornerShape(cornerRadius))
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val center = Offset(width / 2f, height / 2f)

            if (showVinylGrooves) {
                for (radius in listOf(width * 0.15f, width * 0.25f, width * 0.35f, width * 0.42f)) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.07f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                }
            } else {
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, height * 0.2f),
                    end = Offset(width, height * 0.8f),
                    strokeWidth = 2f
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(width * 0.8f, 0f),
                    end = Offset(width * 0.2f, height),
                    strokeWidth = 2f
                )
            }
        }

        if (label != null) {
            Text(
                text = label.take(2).uppercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        } else {
            Icon(
                imageVector = if (showVinylGrooves) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun ArtistAvatar(
    name: String,
    primaryColor: Color,
    secondaryColor: Color,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(primaryColor, secondaryColor, Color(0xFF16141C))
                )
            )
            .border(2.dp, EchoBorderSubtle, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val initials = name.split(" ")
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercase() }
            .joinToString("")

        if (initials.isNotEmpty()) {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.35f).sp
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}
