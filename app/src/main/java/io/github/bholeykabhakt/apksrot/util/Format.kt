package io.github.bholeykabhakt.apksrot.util

import android.content.Context
import android.icu.text.CompactDecimalFormat
import android.text.format.Formatter
import java.util.Locale

fun Context.formatSize(bytes: Long): String = Formatter.formatShortFileSize(this, bytes.coerceAtLeast(0))

/** A count in the locale's short form: 100M, 5K, 1.2B. */
fun formatCount(count: Long, locale: Locale = Locale.getDefault()): String =
    CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).format(count)
