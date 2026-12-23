package net.thunderbird.app.common.feature.mail.download

import androidx.work.NetworkType
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import net.thunderbird.core.android.account.CompleteMessageDownload

class MessageCompletionSchedulerTest {
    @Test
    fun `each setting should allow the right connections`() {
        // Act
        val networkTypes = CompleteMessageDownload.entries.associateWith { it.toNetworkType() }

        // Assert
        assertThat(networkTypes).isEqualTo(
            mapOf(
                CompleteMessageDownload.ALWAYS to NetworkType.CONNECTED,
                CompleteMessageDownload.WIFI_AND_MOBILE_DATA to NetworkType.NOT_ROAMING,
                CompleteMessageDownload.WIFI_ONLY to NetworkType.UNMETERED,
                CompleteMessageDownload.NEVER to null,
            ),
        )
    }
}
