package com.echo.musicplayer.platform

/**
 * Result of selecting a user-chosen local download directory via SAF (`ACTION_OPEN_DOCUMENT_TREE`).
 */
data class PickedFolderResult(
    val treeUri: String = "",
    val displayLabel: String = "",
    val isRestrictedError: Boolean = false,
    val message: String? = null
)

/**
 * Platform Storage Access Framework (SAF) directory picker abstraction for persistent downloads.
 */
expect object PlatformDownloadFolderPicker {
    fun pickFolder(onResult: (PickedFolderResult) -> Unit)
    fun hasValidPersistedFolder(): Boolean
    fun releasePersistedFolder(treeUri: String)
}
