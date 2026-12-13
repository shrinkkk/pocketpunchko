package com.shrinkkk.pocketpunch.storage

import com.shrinkkk.pocketpunch.device.DeviceSnapshot
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Keeps the project in one file in [directory]. Saving writes a temporary file,
 * syncs it to storage and then swaps it in, so a crash mid-save never leaves a
 * half-written project.
 */
class ProjectStore(private val directory: File) {
    private val file = File(directory, FILE_NAME)
    private val temporary = File(directory, "$FILE_NAME.tmp")

    /** Blocking; call off the main thread where possible. Safe to call from several threads. */
    @Synchronized
    fun save(snapshot: DeviceSnapshot) {
        directory.mkdirs()
        FileOutputStream(temporary).use { out ->
            out.write(ProjectCodec.encode(snapshot))
            out.fd.sync()
        }
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    /**
     * The saved project, or null if there is none. A file that can't be read is
     * set aside (renamed .damaged) rather than deleted, and null is returned.
     */
    fun load(): DeviceSnapshot? {
        if (!file.exists()) return null
        return try {
            ProjectCodec.decode(file.readBytes())
        } catch (unreadable: IOException) {
            file.renameTo(File(directory, "$FILE_NAME.damaged"))
            null
        }
    }

    private companion object {
        const val FILE_NAME = "project.ppko"
    }
}
