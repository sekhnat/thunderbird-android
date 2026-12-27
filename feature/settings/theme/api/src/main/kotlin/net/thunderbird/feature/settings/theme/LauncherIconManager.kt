package net.thunderbird.feature.settings.theme

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes

/**
 * Changes the icon that launchers show for the app.
 */
interface LauncherIconManager {
    /**
     * The icons to choose from, or an empty list if this device doesn't support changing the icon.
     */
    val options: List<LauncherIconOption>

    fun getIcon(): LauncherIcon

    fun setIcon(icon: LauncherIcon)
}

data class LauncherIconOption(
    val icon: LauncherIcon,
    @param:DrawableRes val logoResourceId: Int,
    @param:ColorRes val backgroundColorResourceId: Int,
)
