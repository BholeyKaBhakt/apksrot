package io.github.bholeykabhakt.apksrot.download

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes split APKs into one `.apks` archive: a plain zip with every APK at its root, the
 * format SAI, Morphe and most split installers read.
 *
 * Entries are stored, not deflated. APKs are already compressed, so deflating only costs time,
 * and stored entries keep the archive free of zlib differences between devices.
 */
object SplitArchive {
    const val EXTENSION = "apks"

    /** Writes [apks] into [target], the base APK first so readers that take the first entry find it. */
    fun write(apks: List<File>, target: File) {
        require(apks.isNotEmpty()) { "No APKs to archive" }
        val ordered = apks.sortedWith(compareBy({ !it.isBase() }, { it.name }))
        target.parentFile?.mkdirs()
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.setMethod(ZipOutputStream.STORED)
            for (apk in ordered) {
                val entry = ZipEntry(apk.name).apply {
                    method = ZipEntry.STORED
                    size = apk.length()
                    compressedSize = apk.length()
                    crc = apk.crc32()
                }
                zip.putNextEntry(entry)
                apk.inputStream().use { it.copyTo(zip, 64 * 1024) }
                zip.closeEntry()
            }
        }
    }

    private fun File.isBase() = name == "base.apk"

    private fun File.crc32(): Long {
        val crc = CRC32()
        inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                crc.update(buffer, 0, read)
            }
        }
        return crc.value
    }
}
