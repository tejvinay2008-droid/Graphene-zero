package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ui.theme.EchoTextPrimary

/**
 * Small Explicit Badge: 'E' inside a subtle bordered box matching Figma reference.
 */
@Composable
fun ExplicitBadge(
    modifier: Modifier = Modifier,
    tint: Color = EchoTextPrimary
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(tint.copy(alpha = 0.15f))
            .border(1.dp, tint, RoundedCornerShape(3.dp))
            .padding(horizontal = 4.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "E",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            lineHeight = 10.sp
        )
    }
}

