package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.ex

/**
 * Mobile-Friendly Sleep Timer Bottom Sheet.
 * Displays:
 * 1. 15 Minutes
 * 2. 30 Minutes
 * 3. 45 Minutes
 * 4. 60 Minutes
 * 5. Turn Off Timer
 *
 * Real countdown state & automatic playback pausing when expired.
 */
@Composable
fun SleepTimerDialog(
    selectedMinutes: Int?, // null = Off
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    val options = listOf(
        Pair("15 ${s.ex.minutesPlural}", 15),
        Pair("30 ${s.ex.minutesPlural}", 30),
        Pair("45 ${s.ex.minutesPlural}", 45),
        Pair("60 ${s.ex.minutesPlural}", 60),
        Pair(s.ex.turnOffTimer, null)
    )

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.55f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = s.sleepTimerUpper,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = if (selectedMinutes != null) "${s.ex.stoppingPlaybackIn} $selectedMinutes ${s.ex.minutesWord}" else s.ex.autoPauseAudio,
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
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            options.forEach { (label, minutes) ->
                val isSelected = selectedMinutes == minutes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) EchoSurfaceVariant.copy(alpha = 0.45f) else Color.Transparent)
                        .clickable {
                            onSelectMinutes(minutes)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else EchoTextPrimary
                    )

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(EchoSurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
