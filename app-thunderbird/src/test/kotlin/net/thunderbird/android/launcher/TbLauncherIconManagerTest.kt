package net.thunderbird.android.launcher

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import net.thunderbird.feature.settings.theme.LauncherIcon
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val ANDROID_7 = 24

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TbLauncherIconManagerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val testSubject = TbLauncherIconManager(context)

    @Test
    fun `should use the default icon at first`() {
        assertThat(testSubject.getIcon()).isEqualTo(LauncherIcon.DEFAULT)
        assertThat(getLauncherActivities()).containsExactly("net.thunderbird.app.common.MainActivity")
    }

    @Test
    fun `should always have exactly one icon`() {
        (LauncherIcon.entries + LauncherIcon.DEFAULT).forEach { icon ->
            testSubject.setIcon(icon)

            assertThat(testSubject.getIcon()).isEqualTo(icon)
            assertThat(getLauncherActivities().size).isEqualTo(1)
        }
    }

    @Test
    @Config(sdk = [ANDROID_7])
    fun `should not offer icons when adaptive icons are not supported`() {
        assertThat(testSubject.options).isEmpty()
    }

    @Test
    fun `should restore the default icon after an update when there is no icon`() {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, "net.thunderbird.app.common.MainActivity"),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        assertThat(getLauncherActivities()).isEmpty()

        LauncherIconRestoreReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

        assertThat(getLauncherActivities()).containsExactly("net.thunderbird.app.common.MainActivity")
    }

    @Test
    fun `should keep the selected icon after an update`() {
        testSubject.setIcon(LauncherIcon.FOREST)

        LauncherIconRestoreReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

        assertThat(testSubject.getIcon()).isEqualTo(LauncherIcon.FOREST)
        assertThat(getLauncherActivities().size).isEqualTo(1)
    }

    private fun getLauncherActivities(): List<String> {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }
    }
}
