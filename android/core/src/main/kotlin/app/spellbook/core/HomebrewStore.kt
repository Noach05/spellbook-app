package app.spellbook.core

import java.io.File
import java.io.IOException

/** One JSON file per homebrew thing, on this device. */
class HomebrewStore(private val dir: File) {
    fun all(): List<Homebrew> = (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
        .mapNotNull { f -> runCatching { HomebrewJson.decodeFromString(Homebrew.serializer(), f.readText()) }.getOrNull() }
        .filter { !it.broken }.sortedBy { it.name.lowercase() }

    fun save(h: Homebrew) {
        require(isSafeId(h.id)) { "Bad homebrew id" }
        dir.mkdirs()
        val tmp = File(dir, h.id + ".json.tmp")
        tmp.writeText(HomebrewJson.encodeToString(Homebrew.serializer(), h))
        val target = File(dir, h.id + ".json")
        if (!tmp.renameTo(target)) { target.delete(); if (!tmp.renameTo(target)) throw IOException("Could not save ${h.name}") }
    }

    fun delete(id: String) {
        require(isSafeId(id)) { "Bad homebrew id" }
        File(dir, "$id.json").delete()
    }
}
