package com.fsck.k9.sending

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import net.thunderbird.core.android.network.ConnectivityManager
import net.thunderbird.core.preference.GeneralSettingsManager

interface SendConditions {
    val isConnected: Boolean

    /**
     * How long new messages wait before they are sent.
     */
    val waitingTime: Duration
}

internal class DefaultSendConditions(
    private val connectivityManager: ConnectivityManager,
    private val generalSettingsManager: GeneralSettingsManager,
) : SendConditions {
    override val isConnected: Boolean
        get() = connectivityManager.isNetworkAvailable()

    override val waitingTime: Duration
        get() = generalSettingsManager.getConfig().interaction.sendDelaySeconds.seconds
}
