package net.thunderbird.feature.mail.message.list.internal.color

import androidx.navigation.NavGraphBuilder
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.mail.message.list.color.MessageColorRulesNavigation
import net.thunderbird.feature.mail.message.list.color.MessageColorRulesRoute
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesScreen

internal class DefaultMessageColorRulesNavigation : MessageColorRulesNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (MessageColorRulesRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<MessageColorRulesRoute>(basePath = MessageColorRulesRoute.BASE_PATH) {
                MessageColorRulesScreen(onBack = onBack)
            }
        }
    }
}
