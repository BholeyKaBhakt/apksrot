package io.github.bholeykabhakt.apksrot.download

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SplitArchiveTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun apk(name: String, size: Int) =
        File(folder.root, name).apply { writeBytes(ByteArray(size) { (it * 31 + name.length).toByte() }) }

    @Test
    fun `stores every APK at the root with the base first`() {
        val apks = listOf(apk("config.xxhdpi.apk", 300), apk("base.apk", 5000), apk("config.arm64_v8a.apk", 1200))
        val target = File(folder.root, "out/app.apks")

        SplitArchive.write(apks, target)

        ZipFile(target).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(listOf("base.apk", "config.arm64_v8a.apk", "config.xxhdpi.apk"), entries.map { it.name })
            entries.forEach { entry ->
                assertEquals(ZipEntry.STORED, entry.method)
                val original = File(folder.root, entry.name).readBytes()
                assertArrayEquals(original, zip.getInputStream(entry).readBytes())
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses an empty list`() {
        SplitArchive.write(emptyList(), File(folder.root, "empty.apks"))
    }

    @Test
    fun `file names keep the package and a safe version`() {
        assertEquals("com.example-1.2.3.apks", ApkFetcher.fileName("com.example", "1.2.3", "apks"))
        assertEquals("com.example-1.0_beta_2_.apk", ApkFetcher.fileName("com.example", "1.0 beta/(2)", "apk"))
    }
}
