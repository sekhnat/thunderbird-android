package net.thunderbird.android.launcher

import net.thunderbird.app.common.MainActivity

/**
 * Starts the app when an app icon other than the default one is used.
 *
 * [MainActivity] can't be used for this, because it is disabled then. Otherwise launchers would show both icons.
 */
internal class LauncherIconActivity : MainActivity()
