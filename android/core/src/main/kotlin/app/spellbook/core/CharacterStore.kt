package app.spellbook.core

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where characters live. Same idea as the backend's CharacterStore. All calls block: run them off the UI thread. */
interface CharacterStore {
    fun all(): List<Character>
    fun save(c: Character)
    fun delete(id: String)
}

private val SAFE_ID = Regex("[A-Za-z0-9-]+")

private fun checkId(id: String) = require(SAFE_ID.matches(id)) { "Bad character id: $id" }

/** One JSON file per character (`<id>.json`), the same format as backend/data/characters, so files can be copied across. */
class FileCharacterStore(private val dir: File) : CharacterStore {
    override fun all(): List<Character> =
        (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
            .mapNotNull { f -> runCatching { CharacterJson.decode(f.readText()) }.getOrNull() }
            .sortedBy { it.name.lowercase() }

    override fun save(c: Character) {
        checkId(c.id)
        dir.mkdirs()
        val tmp = File(dir, c.id + ".json.tmp")
        tmp.writeText(CharacterJson.encode(c))
        val target = File(dir, c.id + ".json")
        if (!tmp.renameTo(target)) { target.delete(); if (!tmp.renameTo(target)) throw IOException("Could not save ${c.id}") }
    }

    override fun delete(id: String) {
        checkId(id)
        File(dir, "$id.json").delete()
    }
}

/** Talks to the Spring Boot backend (docs/API.md). [baseUrl] like "http://192.168.1.10:8080". */
class RemoteBackend(baseUrl: String) : CharacterStore {
    private val api = baseUrl.trimEnd('/') + "/api"

    fun rulesJson(): String = request("GET", "/rules")

    override fun all(): List<Character> = CharacterJson.decodeList(request("GET", "/characters"))
    override fun save(c: Character) { checkId(c.id); request("PUT", "/characters/${c.id}", CharacterJson.encode(c)) }
    override fun delete(id: String) { checkId(id); request("DELETE", "/characters/$id") }

    private fun request(method: String, path: String, body: String? = null): String {
        val con = URL(api + path).openConnection() as HttpURLConnection
        try {
            con.requestMethod = method
            con.connectTimeout = 5000
            con.readTimeout = 15000
            if (body != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = con.responseCode
            if (code !in 200..299) throw IOException("$method $path failed: HTTP $code")
            return con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            con.disconnect()
        }
    }
}
