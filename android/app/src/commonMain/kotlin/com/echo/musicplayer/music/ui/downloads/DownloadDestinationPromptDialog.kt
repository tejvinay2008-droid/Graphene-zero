package com.echo.musicplayer.music.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.platform.PlatformDownloadFolderPicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary

/**
 * Prompts the user on their first download (when no custom SAF folder has been chosen yet)
 * to pick a local download directory via SAF (`ACTION_OPEN_DOCUMENT_TREE`), or fall back cleanly
 * to MediaStore (`Music/Graphene Zero/` / `Movies/Graphene Zero/`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadDestinationPromptDialog(
    trackTitle: String,
    isVideo: Boolean,
    onProceedWithDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    var folderError by remember { mutableStateOf<String?>(null) }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Select Download Folder",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EchoTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val defaultDest = if (isVideo) "Movies/Graphene Zero/" else "Music/Graphene Zero/"
            val mediaKind = if (isVideo) "MP4/MKV video song" else "MP3/audio song"
            Text(
                text = "Choose a local folder where \"$trackTitle\" ($mediaKind) and future downloads will be saved, or skip to use the default MediaStore folder ($defaultDest).",
                fontSize = 13.sp,
                color = EchoTextSecondary,
                lineHeight = 18.sp
            )

            if (!folderError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF44272B))
                        .border(1.dp, Color(0xFFE57373).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = folderError!!,
                        fontSize = 11.5.sp,
                        color = Color(0xFFFFD6D6),
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EchoSurfaceVariant)
                        .border(1.dp, EchoBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            EchoPreferencesManager.instance.markDownloadFolderPromptSkipped()
                            onDismiss()
                            onProceedWithDownload()
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Use Default",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EchoTextPrimary)
                        .clickable {
                            PlatformDownloadFolderPicker.pickFolder { res ->
                                if (res.isRestrictedError) {
                                    folderError = res.message
                                } else if (res.treeUri.isNotBlank()) {
                                    folderError = null
                                    PlatformStorage.showToast("Folder set: ${res.displayLabel}")
                                    onDismiss()
                                    onProceedWithDownload()
                                } else if (!res.message.isNullOrBlank()) {
                                    folderError = res.message
                                }
                            }
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Choose Folder",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EchoSurface
                    )
                }
            }
        }
    }
}
