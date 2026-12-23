package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import java.nio.charset.Charset
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstMessage

private const val PROPERTY_DISPLAY_NAME = 0x3001
private const val PROPERTY_DATA = 0x3701
private const val PROPERTY_SHORT_FILE_NAME = 0x3704
private const val PROPERTY_METHOD = 0x3705
private const val PROPERTY_FILE_NAME = 0x3707
private const val PROPERTY_SHORT_PATH_NAME = 0x3708
private const val PROPERTY_PATH_NAME = 0x370D
private const val PROPERTY_MIME_TYPE = 0x370E
private const val PROPERTY_CONTENT_ID = 0x3712
private const val PROPERTY_FLAGS = 0x3714

private const val METHOD_EMBEDDED_MESSAGE = 5
private const val FLAG_REFERENCED_BY_HTML = 4

internal class DefaultPstAttachment(
    private val database: NodeDatabase,
    node: Node,
    private val charset: Charset,
    private val depth: Int,
) : PstAttachment {
    private val properties = PropertyList(database, node)

    override val name: String?
        get() = getString(PROPERTY_FILE_NAME) ?: getString(PROPERTY_SHORT_FILE_NAME) ?: getString(PROPERTY_DISPLAY_NAME)
    override val mimeType: String? get() = getString(PROPERTY_MIME_TYPE)

    override val contentId: String? get() = getString(PROPERTY_CONTENT_ID)

    override val isInline: Boolean
        get() = contentId != null && (properties.getInt(PROPERTY_FLAGS) ?: 0) and FLAG_REFERENCED_BY_HTML != 0

    override val linkedPath: String?
        get() = if (hasData) null else getString(PROPERTY_PATH_NAME) ?: getString(PROPERTY_SHORT_PATH_NAME)

    override val isMessage: Boolean get() = properties.getInt(PROPERTY_METHOD) == METHOD_EMBEDDED_MESSAGE

    private val hasData: Boolean get() = properties.getType(PROPERTY_DATA) != null

    override fun openData(): InputStream? {
        return if (properties.getType(PROPERTY_DATA) == TYPE_OBJECT) {
            // An object of another program, like an embedded spreadsheet.
            properties.getObject(PROPERTY_DATA)?.let { database.openData(it).openStream() }
        } else {
            properties.openStream(PROPERTY_DATA)
        }
    }

    override fun readMessage(): PstMessage? {
        if (!isMessage) return null
        return properties.getObject(PROPERTY_DATA)?.let { DefaultPstMessage(database, it, charset, depth + 1) }
    }

    private fun getString(id: Int): String? = properties.getString(id, charset)?.trim()?.ifEmpty { null }
}
