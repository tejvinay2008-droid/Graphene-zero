package com.echo.musicplayer.platform

actual object PlatformDownloadFolderPicker {
    actual fun pickFolder(onResult: (PickedFolderResult) -> Unit) {
        onResult(
            PickedFolderResult(
                isRestrictedError = false,
                message = "Folder picker uses browser storage on web."
            )
        )
    }

    actual fun hasValidPersistedFolder(): Boolean = false

    actual fun releasePersistedFolder(treeUri: String) {}
}
