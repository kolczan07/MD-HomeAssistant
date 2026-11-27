package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdaterTest {
    private fun release(tag: String, vararg files: String) = JSONObject(
        """{"tag_name":"$tag","body":"Nowości\n**Full Changelog**: x","assets":[""" +
            files.joinToString(",") {
                """{"name":"$it","browser_download_url":"https://x/$it","size":5}"""
            } + "]}"
    )

    @Test
    fun comparesVersions() {
        assertTrue(Updater.isNewer("0.4", "0.3"))
        assertTrue(Updater.isNewer("0.10", "0.9"))
        assertTrue(Updater.isNewer("0.4", "0.3-debug"))
        assertFalse(Updater.isNewer("0.3", "0.3-debug"))
        assertFalse(Updater.isNewer("0.3", "0.4"))
    }

    @Test
    fun picksReleaseApk() {
        val info = Updater.releaseAsset(release("v0.4", "MD-Home-debug.apk", "MD-Home-v0.4.apk"))!!
        assertEquals("0.4", info.version)
        assertEquals("https://x/MD-Home-v0.4.apk", info.url)
        assertEquals("Nowości", info.notes)
        assertNull(Updater.releaseAsset(release("v0.4")))
    }

    @Test
    fun picksDebugZipFirst() {
        val info = Updater.debugAsset(release("debug", "MD-Home.apk", "MD-Home-debug.zip"))!!
        assertEquals("https://x/MD-Home-debug.zip", info.url)
        assertNull(Updater.debugAsset(release("debug", "MD-Home.apk")))
    }

    @Test
    fun extractsApkFromZip() {
        val folder = Files.createTempDirectory("update").toFile()
        val zip = File(folder, "update.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("../MD-Home-debug.apk"))
            it.write(byteArrayOf(1, 2, 3))
        }
        val apk = Updater.extractApk(zip)
        assertEquals(folder, apk.parentFile)
        assertArrayEquals(byteArrayOf(1, 2, 3), apk.readBytes())
        folder.deleteRecursively()
    }
}
