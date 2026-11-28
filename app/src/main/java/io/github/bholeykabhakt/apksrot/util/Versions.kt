package io.github.bholeykabhakt.apksrot.util

/**
 * Compares version names by their numeric parts (`1.10` after `1.9`), falling back to text for
 * parts that aren't numbers. Good enough for ordering an app's own releases.
 */
fun compareVersions(a: String, b: String): Int {
    val left = a.split('.', '-', '_', ' ')
    val right = b.split('.', '-', '_', ' ')
    for (i in 0 until maxOf(left.size, right.size)) {
        val x = left.getOrNull(i) ?: return -1
        val y = right.getOrNull(i) ?: return 1
        val xn = x.toLongOrNull()
        val yn = y.toLongOrNull()
        val order = if (xn != null && yn != null) xn.compareTo(yn) else x.compareTo(y, ignoreCase = true)
        if (order != 0) return order
    }
    return 0
}
