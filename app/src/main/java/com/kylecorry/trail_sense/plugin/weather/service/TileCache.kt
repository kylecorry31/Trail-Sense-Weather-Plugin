package com.kylecorry.trail_sense.plugin.weather.service

import java.io.File
import java.time.Duration

/**
 * A size limited disk cache which expires entries based on when they were written
 */
class TileCache(
    private val folder: File,
    private val duration: Duration,
    private val maxEntries: Int,
    private val clock: () -> Long = System::currentTimeMillis
) {

    fun get(key: String): ByteArray? {
        val file = File(folder, key)
        if (!file.isFile || clock() - file.lastModified() !in 0..duration.toMillis()) {
            return null
        }
        return file.readBytes()
    }

    fun put(key: String, value: ByteArray) {
        folder.mkdirs()
        val temp = File.createTempFile("tile", null, folder)
        temp.writeBytes(value)
        temp.setLastModified(clock())
        if (!temp.renameTo(File(folder, key))) {
            temp.delete()
        }
        removeOldest()
    }

    private fun removeOldest() {
        val files = folder.listFiles()?.filter { it.isFile } ?: return
        if (files.size <= maxEntries) {
            return
        }
        files
            .map { it to it.lastModified() }
            .sortedBy { it.second }
            .take(files.size - maxEntries)
            .forEach { it.first.delete() }
    }
}
