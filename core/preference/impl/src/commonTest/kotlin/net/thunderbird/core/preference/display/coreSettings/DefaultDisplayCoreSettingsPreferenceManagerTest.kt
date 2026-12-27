package net.thunderbird.core.preference.display.coreSettings

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.preference.DefaultPreferenceChangeBroker
import net.thunderbird.core.preference.storage.InMemoryStorage
import net.thunderbird.core.preference.storage.Storage
import net.thunderbird.core.preference.storage.StorageEditor
import net.thunderbird.core.preference.storage.StorageProvider

class DefaultDisplayCoreSettingsPreferenceManagerTest {
    private val storageProvider = FakeStorageProvider()

    @Test
    fun `should use the default appearance when nothing is stored`() = runTest {
        val testSubject = createTestSubject()

        assertThat(testSubject.getConfig().appearance).isEqualTo(ThemeAppearance())
    }

    @Test
    fun `should keep the appearance after a restart`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        val appearance = ThemeAppearance(
            colorTheme = ColorTheme.CUSTOM,
            customColor = 0xFF2E7D32.toInt(),
            cornerStyle = CornerStyle.SQUARE,
            font = AppFont.MONOSPACE,
        )

        // Act
        testSubject.save(testSubject.getConfig().copy(appearance = appearance))
        advanceUntilIdle()

        // Assert
        assertThat(createTestSubject().getConfig().appearance).isEqualTo(appearance)
    }

    @Test
    fun `should use the defaults when the stored values are unknown`() = runTest {
        storageProvider.values["colorTheme"] = "REMOVED"
        storageProvider.values["cornerStyle"] = "REMOVED"
        storageProvider.values["appFont"] = "REMOVED"

        assertThat(createTestSubject().getConfig().appearance).isEqualTo(ThemeAppearance())
    }

    private fun TestScope.createTestSubject() = DefaultDisplayCoreSettingsPreferenceManager(
        logger = TestLogger(),
        storageProvider = storageProvider,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        scope = this,
        preferenceChangeBroker = DefaultPreferenceChangeBroker(),
    )
}

private class FakeStorageProvider : StorageProvider {
    val values = mutableMapOf<String, String>()

    override val storage: Storage
        get() = InMemoryStorage(values.toMap(), TestLogger())

    override fun createStorageEditor(): StorageEditor = object : StorageEditor {
        override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())
        override fun putInt(key: String, value: Int) = putString(key, value.toString())
        override fun putLong(key: String, value: Long) = putString(key, value.toString())
        override fun putString(key: String, value: String?) = apply {
            if (value == null) values.remove(key) else values[key] = value
        }
        override fun remove(key: String) = putString(key, null)
        override fun commit() = true
    }
}
