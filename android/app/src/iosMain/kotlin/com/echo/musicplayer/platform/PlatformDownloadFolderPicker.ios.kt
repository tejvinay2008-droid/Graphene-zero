package com.echo.musicplayer.platform

actual object PlatformDownloadFolderPicker {
    actual fun pickFolder(onResult: (PickedFolderResult) -> Unit) {
        val docsDownloads = IosFilePaths.ensureDirectory("${IosFilePaths.documentsRootDir()}/Downloads")
        onResult(
            PickedFolderResult(
                treeUri = docsDownloads,
                displayLabel = "Files / GrapheneZero / Downloads",
                isRestrictedError = false,
                message = "Using iOS Files Documents/GrapheneZero/Downloads."
            )
        )
    }

    actual fun hasValidPersistedFolder(): Boolean = true

    actual fun releasePersistedFolder(treeUri: String) {}
}
