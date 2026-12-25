package net.thunderbird.feature.mail.outlookexport

import net.thunderbird.core.ui.navigation.Navigation

/**
 * The export is finished with its route if the user wants to download all emails of the account instead.
 */
interface OutlookExportNavigation : Navigation<OutlookExportRoute>
