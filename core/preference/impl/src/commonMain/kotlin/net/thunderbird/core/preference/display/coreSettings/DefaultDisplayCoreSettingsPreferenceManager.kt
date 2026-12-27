package net.thunderbird.core.preference.display.coreSettings

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.preference.PreferenceChangeBroker
import net.thunderbird.core.preference.PreferenceChangeSubscriber
import net.thunderbird.core.preference.PreferenceScope
import net.thunderbird.core.preference.storage.Storage
import net.thunderbird.core.preference.storage.StorageProvider
import net.thunderbird.core.preference.storage.getEnumOrDefault
import net.thunderbird.core.preference.storage.putEnum

private const val TAG = "DefaultDisplayCoreSettingsPreferenceManager"

class DefaultDisplayCoreSettingsPreferenceManager(
    private val logger: Logger,
    private val storageProvider: StorageProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private var scope: CoroutineScope = CoroutineScope(SupervisorJob()),
    preferenceChangeBroker: PreferenceChangeBroker,
) : DisplayCoreSettingsPreferenceManager, PreferenceChangeSubscriber {

    init {
        preferenceChangeBroker.subscribe(this)
    }
    private val configState: MutableStateFlow<DisplayCoreSettings> = MutableStateFlow(value = loadConfig())
    private val mutex = Mutex()
    private val storage: Storage
        get() = storageProvider.storage

    override fun getConfig(): DisplayCoreSettings = configState.value

    override fun getConfigFlow(): Flow<DisplayCoreSettings> = configState

    override fun save(config: DisplayCoreSettings) {
        logger.debug(TAG) { "save() called with: config = $config" }
        writeConfig(config)
        configState.update { config }
    }

    private fun loadConfig(): DisplayCoreSettings = DisplayCoreSettings(
        fixedMessageViewTheme = storage.getBoolean(
            DisplayCoreSettingKey.FixedMessageViewTheme.value,
            DISPLAY_SETTINGS_DEFAULT_FIXED_MESSAGE_VIEW_THEME,
        ),
        appTheme = storage.getEnumOrDefault(DisplayCoreSettingKey.Theme.value, DISPLAY_SETTINGS_DEFAULT_APP_THEME),
        messageViewTheme = storage.getEnumOrDefault(
            DisplayCoreSettingKey.MessageViewTheme.value,
            DISPLAY_SETTINGS_DEFAULT_MESSAGE_VIEW_THEME,
        ),
        messageComposeTheme = storage.getEnumOrDefault(
            DisplayCoreSettingKey.MessageComposeTheme.value,
            DISPLAY_SETTINGS_DEFAULT_MESSAGE_COMPOSE_THEME,
        ),
        appLanguage = storage.getStringOrDefault(
            DisplayCoreSettingKey.AppLanguage.value,
            DISPLAY_SETTINGS_DEFAULT_APP_LANGUAGE,
        ),
        splitViewMode = storage.getEnumOrDefault(
            DisplayCoreSettingKey.SplitViewMode.value,
            DISPLAY_SETTINGS_DEFAULT_SPLIT_VIEW_MODE,
        ),
        appearance = loadAppearance(),
    )

    private fun loadAppearance() = ThemeAppearance(
        colorTheme = findByName(DisplayCoreSettingKey.ColorTheme, DISPLAY_SETTINGS_DEFAULT_COLOR_THEME),
        customColor = storage.getInt(
            DisplayCoreSettingKey.CustomThemeColor.value,
            DISPLAY_SETTINGS_DEFAULT_CUSTOM_THEME_COLOR,
        ),
        cornerStyle = findByName(DisplayCoreSettingKey.CornerStyle, DISPLAY_SETTINGS_DEFAULT_CORNER_STYLE),
        font = findByName(DisplayCoreSettingKey.AppFont, DISPLAY_SETTINGS_DEFAULT_APP_FONT),
    )

    /**
     * Unlike [getEnumOrDefault], this ignores unknown values, e.g. a theme that was removed from the app.
     */
    private inline fun <reified T : Enum<T>> findByName(key: DisplayCoreSettingKey, default: T): T {
        val name = storage.getStringOrNull(key.value)
        return enumValues<T>().find { it.name == name } ?: default
    }

    private fun writeConfig(config: DisplayCoreSettings) {
        logger.debug(TAG) { "writeConfig() called with: config = $config" }
        scope.launch(ioDispatcher) {
            mutex.withLock {
                val storageEditor = storageProvider.createStorageEditor()
                storageEditor.putEnum(DisplayCoreSettingKey.Theme.value, config.appTheme)
                storageEditor.putEnum(DisplayCoreSettingKey.MessageViewTheme.value, config.messageViewTheme)
                storageEditor.putEnum(
                    DisplayCoreSettingKey.MessageComposeTheme.value,
                    config.messageComposeTheme,
                )
                storageEditor.putBoolean(
                    DisplayCoreSettingKey.FixedMessageViewTheme.value,
                    config.fixedMessageViewTheme,
                )
                storageEditor.putString(DisplayCoreSettingKey.AppLanguage.value, config.appLanguage)
                storageEditor.putEnum(DisplayCoreSettingKey.SplitViewMode.value, config.splitViewMode)
                storageEditor.putEnum(DisplayCoreSettingKey.ColorTheme.value, config.appearance.colorTheme)
                storageEditor.putInt(DisplayCoreSettingKey.CustomThemeColor.value, config.appearance.customColor)
                storageEditor.putEnum(DisplayCoreSettingKey.CornerStyle.value, config.appearance.cornerStyle)
                storageEditor.putEnum(DisplayCoreSettingKey.AppFont.value, config.appearance.font)
                storageEditor.commit().also { commited ->
                    logger.verbose(TAG) { "writeConfig: storageEditor.commit() resulted in: $commited" }
                }
            }
        }
    }

    override fun receive(scope: PreferenceScope) {
        if (scope == PreferenceScope.ALL || scope == PreferenceScope.DISPLAY_CORE) {
            configState.update { loadConfig() }
        }
    }
}
