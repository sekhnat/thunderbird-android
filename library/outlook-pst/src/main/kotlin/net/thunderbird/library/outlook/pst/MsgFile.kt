package net.thunderbird.library.outlook.pst

import java.io.Closeable
import net.thunderbird.library.outlook.pst.internal.CompoundFile
import net.thunderbird.library.outlook.pst.internal.DefaultPstMessage
import net.thunderbird.library.outlook.pst.internal.MsgMessageStorage

/**
 * A single message saved by Microsoft Outlook. This class can only be used by one thread at a time.
 */
class MsgFile private constructor(private val source: PstSource, val message: PstMessage) : Closeable {
    override fun close() = source.close()

    companion object {
        /**
         * Opens a file. The [source] is closed together with the returned instance.
         *
         * @throws PstException.NotPstFile if the file is something else.
         * @throws PstException.Damaged if the message can't be read.
         */
        fun open(source: PstSource): MsgFile {
            val storage = MsgMessageStorage(CompoundFile(source).root)
            return MsgFile(source, DefaultPstMessage(storage, DEFAULT_CHARSET))
        }
    }
}
