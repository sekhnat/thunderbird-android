package com.fsck.k9.ui.settings.general

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import com.fsck.k9.ui.R
import kotlinx.coroutines.launch
import net.thunderbird.core.preference.download.DownloadLocation

/**
 * Lets the user change the [DownloadLocationSetting] with a [ListPreference].
 *
 * This must be created together with the [fragment], because it receives results from other activities.
 */
internal class DownloadLocationPreferenceBinder(
    private val fragment: Fragment,
    createSetting: () -> DownloadLocationSetting,
) {
    private val setting by lazy(createSetting)
    private var preference: ListPreference? = null

    private val chooseFolderLauncher =
        fragment.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folderUri ->
            if (folderUri != null) {
                setting.useFolder(folderUri)
                updatePreference()
            }
        }

    fun bind(preference: ListPreference) {
        this.preference = preference
        val locations = setting.availableLocations
        preference.entries = locations.map { fragment.getString(it.titleResId) }.toTypedArray()
        preference.entryValues = locations.map { it.name }.toTypedArray()
        preference.onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, newValue ->
            when (DownloadLocation.valueOf(newValue as String)) {
                DownloadLocation.Downloads -> setting.useDownloads()
                DownloadLocation.AskEveryTime -> setting.askEveryTime()
                DownloadLocation.Folder -> chooseFolder()
            }
            updatePreference()
            false
        }
        updatePreference()
    }

    private fun chooseFolder() {
        try {
            chooseFolderLauncher.launch(null)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(fragment.requireContext(), R.string.error_activity_not_found, Toast.LENGTH_LONG).show()
        }
    }

    private fun updatePreference() {
        val preference = preference ?: return
        val location = setting.location
        preference.value = location.name

        if (location == DownloadLocation.Folder) {
            fragment.lifecycleScope.launch {
                preference.summary = setting.getFolderName()
                    ?: fragment.getString(R.string.general_settings_download_location_folder_unavailable)
            }
        } else {
            preference.summary = fragment.getString(location.titleResId)
        }
    }

    private val DownloadLocation.titleResId: Int
        get() = when (this) {
            DownloadLocation.Downloads -> R.string.downloads_folder_name
            DownloadLocation.Folder -> R.string.general_settings_download_location_folder
            DownloadLocation.AskEveryTime -> R.string.general_settings_download_location_ask
        }
}
