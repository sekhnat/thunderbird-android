package app.k9mail.feature.widget.message.list

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.IdRes
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider

/**
 * Sets the colors of widget views to the ones of the chosen theme. With the default theme, the views keep the colors
 * from the layout, which follow the wallpaper on Android 12 and later.
 */
internal class ThemedRemoteViews(
    private val context: Context,
    themeColorsProvider: ThemeColorsProvider,
) {
    private val lightColors = themeColorsProvider.getColors(Theme.LIGHT)
    private val darkColors = themeColorsProvider.getColors(Theme.DARK)

    val hasColors: Boolean = lightColors != null && darkColors != null

    fun setTextColor(views: RemoteViews, @IdRes viewId: Int, color: (ThemeColors) -> Int) =
        setColor(views, viewId, "setTextColor", color)

    fun setBackgroundColor(views: RemoteViews, @IdRes viewId: Int, color: (ThemeColors) -> Int) =
        setColor(views, viewId, "setBackgroundColor", color)

    fun setIconColor(views: RemoteViews, @IdRes viewId: Int, color: (ThemeColors) -> Int) =
        setColor(views, viewId, "setColorFilter", color)

    private fun setColor(views: RemoteViews, viewId: Int, methodName: String, color: (ThemeColors) -> Int) {
        if (lightColors == null || darkColors == null) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The widget host picks the color, so it follows day/night mode changes
            views.setColorInt(viewId, methodName, color(lightColors), color(darkColors))
        } else {
            views.setInt(viewId, methodName, color(if (isNightMode()) darkColors else lightColors))
        }
    }

    private fun isNightMode(): Boolean {
        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMode == Configuration.UI_MODE_NIGHT_YES
    }
}
