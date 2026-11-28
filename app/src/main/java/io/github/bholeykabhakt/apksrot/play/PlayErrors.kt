package io.github.bholeykabhakt.apksrot.play

import android.content.Context
import com.aurora.gplayapi.PlayException
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.download.HashMismatchException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** A short, user-facing explanation of why a Play request or download failed. */
fun Throwable.userMessage(context: Context): String = when (this) {
    is UserFacingException -> message
    else -> context.getString(messageRes())
}

/** A failure whose message is already written for the user. */
class UserFacingException(override val message: String) : Exception(message)

private fun Throwable.messageRes(): Int = when (this) {
    is PlayException.RateLimited -> R.string.error_rate_limited
    is PlayException.NotFound -> R.string.error_not_found
    is PlayException.AppNotPurchased -> R.string.error_paid
    is PlayException.AppNotSupported -> R.string.error_not_supported
    is PlayException.AppRemoved -> R.string.error_removed
    is PlayException.NoFilesAvailable -> R.string.error_no_files
    is PlayException.RequiresAccount -> R.string.error_requires_account
    is PlayException.Unauthorized -> R.string.error_unauthorized
    is PlayException.ServerError -> R.string.error_server
    is UnknownHostException, is ConnectException -> R.string.error_offline
    is SocketTimeoutException -> R.string.error_timeout
    is HashMismatchException -> R.string.error_download_failed
    is IOException -> R.string.error_network
    else -> R.string.error_unknown
}
