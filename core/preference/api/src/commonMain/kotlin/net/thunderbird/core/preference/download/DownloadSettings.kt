package net.thunderbird.core.preference.download

/**
 * Where to save files such as attachments.
 *
 * This isn't part of exported settings, because access to a folder is only granted on this device.
 *
 * @property folderUri The folder the user has chosen. Only used with [DownloadLocation.Folder].
 */
data class DownloadSettings(
    val location: DownloadLocation = DownloadLocation.Downloads,
    val folderUri: String? = null,
) {
    /** Leaves out the folder, because its name can be private. */
    override fun toString(): String = "DownloadSettings(location=$location)"
}

enum class DownloadLocation {
    /** The public folder for downloads of the device. */
    Downloads,

    /** A folder the user has chosen. */
    Folder,
    AskEveryTime,
}
