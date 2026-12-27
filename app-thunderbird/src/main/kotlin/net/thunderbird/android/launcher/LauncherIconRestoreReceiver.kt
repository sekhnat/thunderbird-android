package net.thunderbird.android.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Makes sure that the app has a launcher icon after another version of it was installed.
 *
 * Android keeps [net.thunderbird.app.common.MainActivity] disabled when a version without the other icons is installed,
 * but forgets which of the other icons was enabled.
 */
internal class LauncherIconRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            TbLauncherIconManager(context).restoreMissingIcon()
        }
    }
}
