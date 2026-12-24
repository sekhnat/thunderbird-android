package net.thunderbird.core.preference.download

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.thunderbird.core.preference.storage.StorageProvider
import net.thunderbird.core.preference.storage.putEnum

private const val KEY_LOCATION = "downloadLocation"
private const val KEY_FOLDER_URI = "downloadFolderUri"

class DefaultDownloadSettingsPreferenceManager(
    private val storageProvider: StorageProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) : DownloadSettingsPreferenceManager {
    private val configState = MutableStateFlow(loadConfig())
    private val mutex = Mutex()

    override fun getConfig(): DownloadSettings = configState.value

    override fun getConfigFlow(): Flow<DownloadSettings> = configState

    override fun save(config: DownloadSettings) {
        configState.value = config
        scope.launch(ioDispatcher) {
            mutex.withLock {
                // Always writes the latest value, so the order of several writes doesn't matter
                val latestConfig = configState.value
                storageProvider.createStorageEditor().apply {
                    putEnum(KEY_LOCATION, latestConfig.location)
                    putString(KEY_FOLDER_URI, latestConfig.folderUri)
                    commit()
                }
            }
        }
    }

    private fun loadConfig(): DownloadSettings {
        val storage = storageProvider.storage
        val location = storage.getStringOrNull(KEY_LOCATION)
        return DownloadSettings(
            location = DownloadLocation.entries.firstOrNull { it.name == location } ?: DownloadLocation.Downloads,
            folderUri = storage.getStringOrNull(KEY_FOLDER_URI),
        )
    }
}
