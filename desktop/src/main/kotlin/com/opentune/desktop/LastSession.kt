package com.opentune.desktop

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The queue and place in it when the app last quit, so it opens there, paused. */
@Serializable
internal data class LastSession(val queue: List<Library.Saved>, val index: Int, val positionMs: Long, val durationMs: Long = 0) {
    fun write(file: File) {
        // Written aside and moved over, so quitting mid-write leaves the last good one.
        val aside = File(file.path + ".tmp")
        aside.writeText(Json.encodeToString(serializer(), this))
        java.nio.file.Files.move(aside.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        /** Null for none, or one that can't be read or points outside its own queue. */
        fun read(file: File): LastSession? =
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(serializer(), file.readText()) }.getOrNull()
                ?.takeIf { it.index in it.queue.indices }
    }
}
