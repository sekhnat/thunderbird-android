package net.thunderbird.app.common.feature.mail.download

import com.fsck.k9.mail.AuthenticationFailedException
import com.fsck.k9.mail.CertificateValidationException
import com.fsck.k9.mail.MissingCapabilityException
import java.io.IOException
import java.security.cert.CertificateException
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.feature.mail.download.MailDownloadException

internal suspend fun <T> translateExceptions(block: suspend () -> T): T {
    return try {
        block()
    } catch (e: MessagingException) {
        val causes = generateSequence<Throwable>(e) { it.cause }
        throw when {
            causes.any { it.isLoginProblem } -> MailDownloadException.LoginFailed(e)
            causes.any { it is IOException } -> MailDownloadException.ConnectionFailed(e)
            else -> MailDownloadException.FolderFailed(e)
        }
    }
}

private val Throwable.isLoginProblem: Boolean
    get() = this is AuthenticationFailedException ||
        this is CertificateValidationException ||
        this is CertificateException ||
        this is MissingCapabilityException
