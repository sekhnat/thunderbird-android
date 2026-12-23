package net.thunderbird.library.outlook.pst.internal

import java.nio.charset.Charset
import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstBody
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.PstRecipient
import net.thunderbird.library.outlook.pst.createAddress

private const val RECIPIENT_TABLE_NODE_ID = 0x692
private const val ATTACHMENT_TABLE_NODE_ID = 0x671
private const val MAX_DEPTH = 20

private const val PROPERTY_MESSAGE_CLASS = 0x001A
private const val PROPERTY_IMPORTANCE = 0x0017
private const val PROPERTY_SUBJECT = 0x0037
private const val PROPERTY_CLIENT_SUBMIT_TIME = 0x0039
private const val PROPERTY_REPRESENTING_NAME = 0x0042
private const val PROPERTY_REPRESENTING_ADDRESS_TYPE = 0x0064
private const val PROPERTY_REPRESENTING_ADDRESS = 0x0065
private const val PROPERTY_REPRESENTING_SMTP_ADDRESS = 0x5D02
private const val PROPERTY_TRANSPORT_HEADERS = 0x007D
private const val PROPERTY_SENDER_NAME = 0x0C1A
private const val PROPERTY_SENDER_ADDRESS_TYPE = 0x0C1E
private const val PROPERTY_SENDER_ADDRESS = 0x0C1F
private const val PROPERTY_SENDER_SMTP_ADDRESS = 0x5D01
private const val PROPERTY_DELIVERY_TIME = 0x0E06
private const val PROPERTY_CREATION_TIME = 0x3007
private const val PROPERTY_MESSAGE_FLAGS = 0x0E07
private const val PROPERTY_SEARCH_KEY = 0x300B
private const val PROPERTY_INTERNET_MESSAGE_ID = 0x1035
private const val PROPERTY_REFERENCES = 0x1039
private const val PROPERTY_IN_REPLY_TO = 0x1042
private const val PROPERTY_LAST_VERB = 0x1081
private const val PROPERTY_FLAG_STATUS = 0x1090
private const val PROPERTY_INTERNET_CODEPAGE = 0x3FDE
private const val PROPERTY_CODEPAGE = 0x3FFD

private const val COLUMN_ADDRESS_TYPE = 0x3002
private const val COLUMN_RECIPIENT_TYPE = 0x0C15
private const val COLUMN_NAME = 0x3001
private const val COLUMN_ADDRESS = 0x3003
private const val COLUMN_SMTP_ADDRESS = 0x39FE
private const val RECIPIENT_TYPE_MASK = 0xF
private const val RECIPIENT_TO = 1
private const val RECIPIENT_CC = 2
private const val RECIPIENT_BCC = 3

private const val FLAG_READ = 0x1
private const val FLAG_UNSENT = 0x8
private const val FLAG_STATUS_FLAGGED = 2
private const val VERB_REPLY = 102
private const val VERB_REPLY_ALL = 103
private const val VERB_FORWARD = 104

private const val SUBJECT_PREFIX_MARKER = '\u0001'
private const val SUBJECT_PREFIX_LENGTH = 2

internal class DefaultPstMessage(
    private val database: NodeDatabase,
    node: Node,
    defaultCharset: Charset,
    private val depth: Int = 0,
) : PstMessage {
    private val properties = PropertyList(database, node)
    private val charset: Charset = getCharset(PROPERTY_CODEPAGE)
        ?: getCharset(PROPERTY_INTERNET_CODEPAGE)
        ?: defaultCharset
    private val flags = properties.getInt(PROPERTY_MESSAGE_FLAGS) ?: 0

    override val messageClass: String get() = getString(PROPERTY_MESSAGE_CLASS).orEmpty()

    override val searchKey: ByteArray get() = properties.getBinary(PROPERTY_SEARCH_KEY) ?: ByteArray(0)

    override val subject: String?
        get() = getString(PROPERTY_SUBJECT)?.let { subject ->
            // Two characters can contain the length of a prefix like "Re:".
            if (subject.startsWith(SUBJECT_PREFIX_MARKER)) subject.drop(SUBJECT_PREFIX_LENGTH) else subject
        }

    override val transportHeaders: String? get() = getString(PROPERTY_TRANSPORT_HEADERS)

    override val messageId: String? get() = getString(PROPERTY_INTERNET_MESSAGE_ID)
    override val inReplyTo: String? get() = getString(PROPERTY_IN_REPLY_TO)
    override val references: String? get() = getString(PROPERTY_REFERENCES)

    override val sentTime: Long? get() = properties.getTime(PROPERTY_CLIENT_SUBMIT_TIME)

    override val receivedTime: Long? get() = properties.getTime(PROPERTY_DELIVERY_TIME)

    override val creationTime: Long? get() = properties.getTime(PROPERTY_CREATION_TIME)

    override val isRead: Boolean get() = flags and FLAG_READ != 0
    override val isDraft: Boolean get() = flags and FLAG_UNSENT != 0
    override val isFlagged: Boolean get() = properties.getInt(PROPERTY_FLAG_STATUS) == FLAG_STATUS_FLAGGED
    override val isAnswered: Boolean get() = properties.getInt(PROPERTY_LAST_VERB) in VERB_REPLY..VERB_REPLY_ALL
    override val isForwarded: Boolean get() = properties.getInt(PROPERTY_LAST_VERB) == VERB_FORWARD

    override val importance: Int get() = properties.getInt(PROPERTY_IMPORTANCE) ?: 1

    override val from: PstAddress?
        get() = createAddress(
            name = getString(PROPERTY_REPRESENTING_NAME),
            type = getString(PROPERTY_REPRESENTING_ADDRESS_TYPE),
            address = getString(PROPERTY_REPRESENTING_ADDRESS),
            smtpAddress = getString(PROPERTY_REPRESENTING_SMTP_ADDRESS),
        )

    override val sender: PstAddress?
        get() = createAddress(
            name = getString(PROPERTY_SENDER_NAME),
            type = getString(PROPERTY_SENDER_ADDRESS_TYPE),
            address = getString(PROPERTY_SENDER_ADDRESS),
            smtpAddress = getString(PROPERTY_SENDER_SMTP_ADDRESS),
        )

    override fun readBody(): PstBody = BodyReader(properties, charset).read()

    override fun readRecipients(): List<PstRecipient> {
        val node = properties.subnodes[RECIPIENT_TABLE_NODE_ID] ?: return emptyList()
        return buildList {
            Table(database, node).forEachRow { row ->
                val address = createAddress(
                    name = row.getString(COLUMN_NAME, charset),
                    type = row.getString(COLUMN_ADDRESS_TYPE, charset),
                    address = row.getString(COLUMN_ADDRESS, charset),
                    smtpAddress = row.getString(COLUMN_SMTP_ADDRESS, charset),
                )
                val type = when ((row.getInt(COLUMN_RECIPIENT_TYPE) ?: RECIPIENT_TO) and RECIPIENT_TYPE_MASK) {
                    RECIPIENT_TO -> PstRecipient.Type.TO
                    RECIPIENT_CC -> PstRecipient.Type.CC
                    RECIPIENT_BCC -> PstRecipient.Type.BCC
                    else -> null
                }
                if (address != null && type != null) add(PstRecipient(type, address))
            }
        }
    }

    override fun readAttachments(): List<PstAttachment> {
        val tableNode = properties.subnodes[ATTACHMENT_TABLE_NODE_ID] ?: return emptyList()
        checkData(depth < MAX_DEPTH) { "Too many nested messages" }
        return Table(database, tableNode).rowIds.map { id ->
            val node = properties.subnodes[id] ?: damaged("Attachment doesn't exist")
            DefaultPstAttachment(database, node, charset, depth)
        }
    }

    private fun getCharset(propertyId: Int): Charset? = properties.getInt(propertyId)?.let(::charsetForCodepage)

    private fun getString(id: Int): String? = properties.getString(id, charset)?.ifEmpty { null }
}
