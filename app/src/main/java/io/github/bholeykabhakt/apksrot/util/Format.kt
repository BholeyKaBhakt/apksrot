package io.github.bholeykabhakt.apksrot.util

import android.content.Context
import android.text.format.Formatter

fun Context.formatSize(bytes: Long): String = Formatter.formatShortFileSize(this, bytes.coerceAtLeast(0))
