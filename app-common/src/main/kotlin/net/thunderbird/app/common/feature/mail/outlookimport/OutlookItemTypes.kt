package net.thunderbird.app.common.feature.mail.outlookimport

import net.thunderbird.library.outlook.pst.PstMessage

/** Types of items that aren't emails. Unknown types are accepted, so that nothing gets lost unnoticed. */
private val IGNORED_CLASSES = listOf(
    "IPM.AbchPerson",
    "IPM.Activity",
    "IPM.Appointment",
    "IPM.Configuration",
    "IPM.Contact",
    "IPM.DistList",
    "IPM.Microsoft",
    "IPM.StickyNote",
    "IPM.Task",
)

/** Outlook stores other things like contacts the same way as emails. */
internal val PstMessage.isEmail: Boolean
    get() = IGNORED_CLASSES.none { ignoredClass ->
        messageClass.equals(ignoredClass, ignoreCase = true) ||
            messageClass.startsWith("$ignoredClass.", ignoreCase = true)
    }
