package net.thunderbird.library.outlook.pst

import java.io.IOException

sealed class PstException(message: String) : IOException(message) {
    /** The file is something else, or its beginning is damaged. */
    class NotPstFile(message: String) : PstException(message)

    /** The file uses a variant of the format that can't be read. */
    class Unsupported(message: String) : PstException(message)

    /** A part of the file contains invalid data. Other parts may still be readable. */
    class Damaged(message: String) : PstException(message)
}
