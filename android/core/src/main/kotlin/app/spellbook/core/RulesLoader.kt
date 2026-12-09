package app.spellbook.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Read-only view of a rules folder: the backend's `rules/` on disk, or the app's bundled assets. */
interface RuleSource {
    /** Names of the entries in a folder ("" is the root), or empty if it does not exist. */
    fun list(path: String): List<String>

    /** File contents, or null if missing. */
    fun read(path: String): String?
}

class FileRuleSource(private val root: File) : RuleSource {
    override fun list(path: String): List<String> = File(root, path).list()?.toList() ?: emptyList()
    override fun read(path: String): String? = File(root, path).takeIf { it.isFile }?.readText()
}

/**
 * Kotlin port of backend RulesLoader.java: merges rule packs into the same JSON the backend serves at GET /api/rules.
 * Keys: "classes/<name>", "spells/level-N", "races", "feats", "backgrounds", "skills", "_packs".
 * Packs are applied in order; a later pack replaces an earlier record with the same name. A class comes from the
 * first pack that has it; subclass files attach to the class named in their `class` field.
 */
class RulesLoader(private val src: RuleSource, private val packs: List<String>) {
    private val json = Rules.json

    fun loadJson(): JsonObject {
        val out = sortedMapOf<String, JsonElement>()
        val dirs = packs.filter { src.list(it).isNotEmpty() }
        val info = dirs.map { p ->
            val m = src.read("$p/pack.json")?.let { json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())
            if (m.containsKey("id")) m else JsonObject(m + ("id" to JsonPrimitive(p)))
        }
        // 1. classes (first pack wins)
        for (d in dirs) for (f in files("$d/class")) {
            val key = "classes/" + base(f)
            if (key !in out) out[key] = withPack(read("$d/class/$f").jsonObject, d)
        }
        // 2. subclasses attach to their class
        for (d in dirs) for (f in files("$d/subclass")) {
            val s = read("$d/subclass/$f").jsonObject
            val key = "classes/" + ((s["class"] as? JsonPrimitive)?.contentOrNull ?: continue)
            val c = out[key] as? JsonObject ?: continue
            val id = (s["id"] as? JsonPrimitive)?.contentOrNull ?: continue
            val subs = (c["subclasses"] as? JsonObject).orEmpty() + (id to withPack(JsonObject(s - "class" - "id"), d))
            out[key] = JsonObject(c + ("subclasses" to JsonObject(subs)))
        }
        // 3. everything else is a list of records
        for (d in dirs) {
            for (cat in src.list(d).filter { !it.contains('.') }.sorted()) {
                if (cat == "class" || cat == "subclass") continue
                for (f in files("$d/$cat")) {
                    val key = if (cat == "spells") "spells/" + base(f) else base(f)
                    val cur = (out[key] as? JsonArray)?.toMutableList() ?: mutableListOf()
                    for (e in read("$d/$cat/$f") as JsonArray) {
                        val o = withPack(e.jsonObject, d)
                        val i = cur.indexOfFirst { name(it) == name(o) }
                        if (i >= 0) cur.removeAt(i)
                        cur.add(o)
                    }
                    out[key] = JsonArray(cur)
                }
            }
        }
        out["_packs"] = JsonArray(info)
        return JsonObject(out)
    }

    fun load(): Rules = Rules.from(loadJson())

    private fun read(path: String): JsonElement = json.parseToJsonElement(src.read(path) ?: error("missing $path"))
    private fun files(dir: String) = src.list(dir).filter { it.endsWith(".json") && !it.startsWith("_") }.sorted()
    private fun base(f: String) = f.removeSuffix(".json")
    private fun withPack(o: JsonObject, pack: String) = JsonObject(o + ("pack" to JsonPrimitive(pack)))
    private fun name(e: JsonElement) = ((e as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
}
