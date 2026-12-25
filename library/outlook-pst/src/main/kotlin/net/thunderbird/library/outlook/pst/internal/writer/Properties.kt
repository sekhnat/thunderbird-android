package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.internal.TYPE_BINARY
import net.thunderbird.library.outlook.pst.internal.TYPE_BOOLEAN
import net.thunderbird.library.outlook.pst.internal.TYPE_INT32
import net.thunderbird.library.outlook.pst.internal.TYPE_STRING
import net.thunderbird.library.outlook.pst.internal.TYPE_TIME

/**
 * The IDs of properties. They are described in [MS-OXPROPS].
 */
internal object PropertyIds {
    const val NAME_ID_BUCKET_COUNT = 0x0001
    const val NAME_ID_GUIDS = 0x0002
    const val NAME_ID_ENTRIES = 0x0003
    const val NAME_ID_STRINGS = 0x0004
    const val NAME_ID_FIRST_BUCKET = 0x1000
    const val IMPORTANCE = 0x0017
    const val MESSAGE_CLASS = 0x001A
    const val PRIORITY = 0x0026
    const val SENSITIVITY = 0x0036
    const val SUBJECT = 0x0037
    const val CLIENT_SUBMIT_TIME = 0x0039
    const val REPRESENTING_SEARCH_KEY = 0x003B
    const val REPRESENTING_ENTRY_ID = 0x0041
    const val REPRESENTING_NAME = 0x0042
    const val REPRESENTING_ADDRESS_TYPE = 0x0064
    const val REPRESENTING_ADDRESS = 0x0065
    const val CONVERSATION_TOPIC = 0x0070
    const val TRANSPORT_HEADERS = 0x007D
    const val RECIPIENT_TYPE = 0x0C15
    const val SENDER_ENTRY_ID = 0x0C19
    const val SENDER_NAME = 0x0C1A
    const val SENDER_SEARCH_KEY = 0x0C1D
    const val SENDER_ADDRESS_TYPE = 0x0C1E
    const val SENDER_ADDRESS = 0x0C1F
    const val DISPLAY_BCC = 0x0E02
    const val DISPLAY_CC = 0x0E03
    const val DISPLAY_TO = 0x0E04
    const val DELIVERY_TIME = 0x0E06
    const val MESSAGE_FLAGS = 0x0E07
    const val MESSAGE_SIZE = 0x0E08
    const val RESPONSIBILITY = 0x0E0F
    const val MESSAGE_STATUS = 0x0E17
    const val RTF_IN_SYNC = 0x0E1F
    const val ATTACH_SIZE = 0x0E20
    const val ATTACH_NUMBER = 0x0E21
    const val REPL_FLAGS = 0x0E38
    const val RECORD_KEY = 0x0FF9
    const val OBJECT_TYPE = 0x0FFE
    const val ENTRY_ID = 0x0FFF
    const val BODY = 0x1000
    const val HTML = 0x1013
    const val NATIVE_BODY = 0x1016
    const val INTERNET_MESSAGE_ID = 0x1035
    const val REFERENCES = 0x1039
    const val IN_REPLY_TO = 0x1042
    const val ICON_INDEX = 0x1080
    const val LAST_VERB = 0x1081
    const val LAST_VERB_TIME = 0x1082
    const val FLAG_STATUS = 0x1090
    const val FOLLOW_UP_ICON = 0x1095
    const val DISPLAY_NAME = 0x3001
    const val ADDRESS_TYPE = 0x3002
    const val EMAIL_ADDRESS = 0x3003
    const val CREATION_TIME = 0x3007
    const val MODIFICATION_TIME = 0x3008
    const val SEARCH_KEY = 0x300B
    const val VALID_FOLDER_MASK = 0x35DF
    const val VISIBLE_ROOT_ENTRY_ID = 0x35E0
    const val DELETED_ITEMS_ENTRY_ID = 0x35E3
    const val SEARCH_ROOT_ENTRY_ID = 0x35E7
    const val CONTENT_COUNT = 0x3602
    const val UNREAD_COUNT = 0x3603
    const val HAS_SUBFOLDERS = 0x360A
    const val CONTAINER_CLASS = 0x3613
    const val ATTACH_DATA = 0x3701
    const val ATTACH_EXTENSION = 0x3703
    const val ATTACH_FILE_NAME = 0x3704
    const val ATTACH_METHOD = 0x3705
    const val ATTACH_LONG_FILE_NAME = 0x3707
    const val RENDERING_POSITION = 0x370B
    const val ATTACH_MIME_TYPE = 0x370E
    const val ATTACH_CONTENT_ID = 0x3712
    const val ATTACH_FLAGS = 0x3714
    const val DISPLAY_TYPE = 0x3900
    const val SMTP_ADDRESS = 0x39FE
    const val SEVEN_BIT_DISPLAY_NAME = 0x39FF
    const val TRANSMITTABLE_NAME = 0x3A20
    const val SEND_RICH_INFO = 0x3A40
    const val INTERNET_CODEPAGE = 0x3FDE
    const val SENDER_SMTP_ADDRESS = 0x5D01
    const val REPRESENTING_SMTP_ADDRESS = 0x5D02
    const val PASSWORD = 0x67FF
    const val ATTACHMENT_HIDDEN = 0x7FFE
}

/**
 * The columns every file has to use for the different kinds of tables. See [MS-PST] section 2.4.
 *
 * The document lists 0x0E30 with another type, but in files created by Outlook it is binary data. The example in
 * section 3.11 shows that as well.
 */
@Suppress("MagicNumber")
internal object TableLayouts {
    val HIERARCHY = TableLayout(
        mapOf(
            0x0E30 to TYPE_BINARY,
            0x0E33 to TYPE_INT64,
            0x0E34 to TYPE_BINARY,
            PropertyIds.REPL_FLAGS to TYPE_INT32,
            PropertyIds.DISPLAY_NAME to TYPE_STRING,
            PropertyIds.CONTENT_COUNT to TYPE_INT32,
            PropertyIds.UNREAD_COUNT to TYPE_INT32,
            PropertyIds.HAS_SUBFOLDERS to TYPE_BOOLEAN,
            PropertyIds.CONTAINER_CLASS to TYPE_STRING,
            0x6635 to TYPE_INT32,
            0x6636 to TYPE_INT32,
        ),
    )

    val CONTENTS = TableLayout(
        mapOf(
            PropertyIds.IMPORTANCE to TYPE_INT32,
            PropertyIds.MESSAGE_CLASS to TYPE_STRING,
            PropertyIds.SENSITIVITY to TYPE_INT32,
            PropertyIds.SUBJECT to TYPE_STRING,
            PropertyIds.CLIENT_SUBMIT_TIME to TYPE_TIME,
            PropertyIds.REPRESENTING_NAME to TYPE_STRING,
            0x0057 to TYPE_BOOLEAN,
            0x0058 to TYPE_BOOLEAN,
            PropertyIds.CONVERSATION_TOPIC to TYPE_STRING,
            0x0071 to TYPE_BINARY,
            PropertyIds.DISPLAY_CC to TYPE_STRING,
            PropertyIds.DISPLAY_TO to TYPE_STRING,
            PropertyIds.DELIVERY_TIME to TYPE_TIME,
            PropertyIds.MESSAGE_FLAGS to TYPE_INT32,
            PropertyIds.MESSAGE_SIZE to TYPE_INT32,
            PropertyIds.MESSAGE_STATUS to TYPE_INT32,
            0x0E30 to TYPE_BINARY,
            0x0E33 to TYPE_INT64,
            0x0E34 to TYPE_BINARY,
            PropertyIds.REPL_FLAGS to TYPE_INT32,
            0x0E3C to TYPE_BINARY,
            0x0E3D to TYPE_BINARY,
            0x1097 to TYPE_INT32,
            PropertyIds.MODIFICATION_TIME to TYPE_TIME,
            0x65C6 to TYPE_INT32,
        ),
    )

    val ASSOCIATED_CONTENTS = TableLayout(
        mapOf(
            PropertyIds.MESSAGE_CLASS to TYPE_STRING,
            PropertyIds.MESSAGE_FLAGS to TYPE_INT32,
            PropertyIds.MESSAGE_STATUS to TYPE_INT32,
            PropertyIds.DISPLAY_NAME to TYPE_STRING,
            0x6800 to TYPE_STRING,
            0x6803 to TYPE_BOOLEAN,
            0x6805 to TYPE_MULTIPLE_INT32,
            0x7003 to TYPE_INT32,
            0x7004 to TYPE_BINARY,
            0x7005 to TYPE_BINARY,
            0x7006 to TYPE_STRING,
            0x7007 to TYPE_INT32,
        ),
    )

    val SEARCH_CONTENTS = TableLayout(
        mapOf(
            PropertyIds.IMPORTANCE to TYPE_INT32,
            PropertyIds.MESSAGE_CLASS to TYPE_STRING,
            PropertyIds.SENSITIVITY to TYPE_INT32,
            PropertyIds.SUBJECT to TYPE_STRING,
            PropertyIds.REPRESENTING_NAME to TYPE_STRING,
            0x0057 to TYPE_BOOLEAN,
            PropertyIds.DISPLAY_CC to TYPE_STRING,
            PropertyIds.DISPLAY_TO to TYPE_STRING,
            0x0E05 to TYPE_STRING,
            PropertyIds.DELIVERY_TIME to TYPE_TIME,
            PropertyIds.MESSAGE_FLAGS to TYPE_INT32,
            PropertyIds.MESSAGE_SIZE to TYPE_INT32,
            PropertyIds.MESSAGE_STATUS to TYPE_INT32,
            0x0E2A to TYPE_BOOLEAN,
            PropertyIds.MODIFICATION_TIME to TYPE_TIME,
            0x67F1 to TYPE_INT32,
        ),
    )

    private val RECIPIENT_COLUMNS = mapOf(
        PropertyIds.RECIPIENT_TYPE to TYPE_INT32,
        PropertyIds.RESPONSIBILITY to TYPE_BOOLEAN,
        PropertyIds.RECORD_KEY to TYPE_BINARY,
        PropertyIds.OBJECT_TYPE to TYPE_INT32,
        PropertyIds.ENTRY_ID to TYPE_BINARY,
        PropertyIds.DISPLAY_NAME to TYPE_STRING,
        PropertyIds.ADDRESS_TYPE to TYPE_STRING,
        PropertyIds.EMAIL_ADDRESS to TYPE_STRING,
        PropertyIds.SEARCH_KEY to TYPE_BINARY,
        PropertyIds.DISPLAY_TYPE to TYPE_INT32,
        PropertyIds.SEVEN_BIT_DISPLAY_NAME to TYPE_STRING,
        PropertyIds.SEND_RICH_INFO to TYPE_BOOLEAN,
    )

    /** The columns that are used for new messages. */
    val RECIPIENTS_TEMPLATE = TableLayout(RECIPIENT_COLUMNS)

    val RECIPIENTS = TableLayout(
        RECIPIENT_COLUMNS + mapOf(
            PropertyIds.SMTP_ADDRESS to TYPE_STRING,
            PropertyIds.TRANSMITTABLE_NAME to TYPE_STRING,
        ),
    )

    val ATTACHMENTS = TableLayout(
        mapOf(
            PropertyIds.ATTACH_SIZE to TYPE_INT32,
            PropertyIds.ATTACH_FILE_NAME to TYPE_STRING,
            PropertyIds.ATTACH_METHOD to TYPE_INT32,
            PropertyIds.RENDERING_POSITION to TYPE_INT32,
        ),
    )
}
