package app.spellbook.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// Import a public D&D Beyond character. The address it is read from is not documented by D&D Beyond and can change:
// everything here treats a missing or odd field as "not there" instead of failing.

/** Why an import could not be done, in words for the player. */
class DdbException(message: String) : IOException(message)

/** [portraitUrl]: the picture chosen on D&D Beyond, if any. [notes]: what could not be taken over, or needs checking by the player. */
data class DdbImport(val character: Character, val notes: List<String>, val portraitUrl: String? = null)

/** The character number in a D&D Beyond link (".../characters/12345", with or without a name behind it) or typed alone. */
fun ddbId(text: String): String? =
    (Regex("characters?/(\\d{1,15})(?!\\d)").find(text) ?: Regex("^\\s*(\\d{1,15})\\s*$").find(text))?.groupValues?.get(1)

/** Downloads character [id] from D&D Beyond. Blocks: call it off the UI thread. */
fun fetchDdb(id: String): String {
    require(id.isNotEmpty() && id.all { it in '0'..'9' }) { "Bad character number" }
    val con = URL("https://character-service.dndbeyond.com/character/v5/character/$id").openConnection() as HttpURLConnection
    try {
        con.connectTimeout = 10000
        con.readTimeout = 20000
        con.setRequestProperty("Accept", "application/json")
        con.setRequestProperty("User-Agent", "character-import/1.0") // the default one names the phone model
        val code = try { con.responseCode } catch (e: IOException) { throw DdbException("Could not reach D&D Beyond. Are you online?") }
        when (code) {
            in 200..299 -> Unit
            // Its own "not allowed" answer is JSON; a firewall's is a web page
            401, 403 -> if (runCatching { con.errorStream.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrDefault("").trimStart().startsWith("<"))
                throw DdbException("D&D Beyond refused the download. Try again later.")
            else throw DdbException("D&D Beyond won't show this character. Set its privacy to Public on D&D Beyond and try again.")
            404, 409 -> throw DdbException("D&D Beyond has no character with number $id.")
            429 -> throw DdbException("Too many requests to D&D Beyond. Wait a minute and try again.")
            else -> throw DdbException("D&D Beyond answered with an error (HTTP $code). Try again later.")
        }
        return try { con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: IOException) { throw DdbException("The connection to D&D Beyond was lost. Try again.") }
    } finally {
        con.disconnect()
    }
}

/** Only D&D Beyond's own pictures, without the part of the address that asks for a small version. */
fun ddbPictureUrl(url: String?): String? = runCatching { URL(url ?: return null) }.getOrNull()
    ?.takeIf { it.protocol == "https" && it.userInfo == null && it.port == -1 && (it.host == "dndbeyond.com" || it.host.endsWith(".dndbeyond.com")) }
    ?.let { "https://${it.host}${it.path}" }

private const val MAX_PICTURE = 15_000_000

/** Downloads a picture from [ddbPictureUrl]; null when that fails, the import goes on without it. Blocks like [fetchDdb]. */
fun fetchDdbPicture(url: String): ByteArray? = runCatching {
    val con = URL(ddbPictureUrl(url) ?: return null).openConnection() as HttpURLConnection
    try {
        con.connectTimeout = 10000
        con.readTimeout = 20000
        con.instanceFollowRedirects = false
        con.setRequestProperty("User-Agent", "character-import/1.0")
        if (con.responseCode != 200 || con.contentLength > MAX_PICTURE) return null
        con.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16384)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_PICTURE) return null
            }
            out.toByteArray()
        }
    } finally {
        con.disconnect()
    }
}.getOrNull()

// ---- Reading JSON that may miss anything ----

private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
private val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()
private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
private val JsonElement?.num: Double? get() = (this as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
private val JsonElement?.int: Int? get() = num?.toInt()
private val JsonElement?.yes: Boolean get() = (this as? JsonPrimitive)?.contentOrNull == "true"

// ---- Matching names ----

/** "Tasha’s Hideous Laughter" and "Tasha's hideous laughter" are the same. */
private fun norm(s: String): String = s.lowercase().replace("(legacy)", "").filter { it.isLetterOrDigit() || it == '+' }

/** The record called [name], also as the SRD names it: "Acid Arrow" for "Melf's Acid Arrow". */
private fun <T> List<T>.named(name: String?, of: (T) -> String): T? {
    val n = norm(name ?: return null)
    return find { norm(of(it)) == n } ?: find { norm(of(it).replace(Regex("^\\w+['’]s "), "")) == n }
}

/** [word] is in [label] as whole words: "High Elf" in "High Elf Lineage", but "Red" not in "Sacred". */
private fun mentions(label: String, word: String) = Regex("(?i)(?<!\\w)${Regex.escape(word)}(?!\\w)").containsMatchIn(label)

private val DDB_CONDITIONS = listOf("blinded", "charmed", "deafened", "exhaustion", "frightened", "grappled", "incapacitated", "invisible",
    "paralyzed", "petrified", "poisoned", "prone", "restrained", "stunned", "unconscious")

/** D&D Beyond's numbers for skills (characterValues). */
private val DDB_SKILLS = mapOf(2 to "Athletics", 3 to "Acrobatics", 4 to "Sleight of Hand", 5 to "Stealth", 6 to "Arcana", 7 to "History",
    8 to "Investigation", 9 to "Nature", 10 to "Religion", 11 to "Animal Handling", 12 to "Insight", 13 to "Medicine", 14 to "Perception",
    15 to "Survival", 16 to "Deception", 17 to "Intimidation", 18 to "Performance", 19 to "Persuasion")

private const val CUSTOM_NAME = 8
private const val CUSTOM_SKILL = 26
private const val CUSTOM_SAVE = 41
private const val CUSTOM_PROFICIENT = 3
private const val CUSTOM_EXPERT = 4
private const val CUSTOM_NONE = 1
private const val FIRST_2024_SOURCE = 145

/**
 * Turns D&D Beyond's character JSON into a [Character]. [rules]: all rules in the app, also from books that are off.
 * [newId] gives ids for the character and its items. Throws [DdbException] when the app can't hold the character.
 */
fun importDdb(text: String, rules: Rules, newId: () -> String): DdbImport =
    DdbReader(text, rules, newId).read()

private class DdbReader(text: String, val rules: Rules, val newId: () -> String) {
    private val root = runCatching { Rules.json.parseToJsonElement(text) }.getOrNull()
    private val data: JsonElement = (root["data"] as? JsonObject)?.takeIf { it["classes"] != null }
        ?: throw DdbException("D&D Beyond sent something this app can't read. They may have changed their site.")
    private val notes = mutableListOf<String>()

    private val ddbClass = data["classes"].list.let { all ->
        if (all.isEmpty()) throw DdbException("This character has no class yet on D&D Beyond.")
        if (all.size > 1) throw DdbException("This is a multiclass character (${all.joinToString { it["definition"]["name"].text ?: "?" }}). The app only supports one class.")
        all[0]
    }
    private val level = ddbClass["level"].int ?: 1
    private val cls: ClassDef = ddbClass["definition"]["name"].text.let { n ->
        rules.classes.values.toList().named(n) { it.name }
            ?: throw DdbException("The app doesn't have the class ${n ?: "of this character"} yet. It has: ${rules.classes.values.joinToString { it.name }}.")
    }

    // ---- Choices ----

    /** Names of everything picked for a [group] ("race", "class", "feat"...). */
    private fun picks(group: String): List<String> {
        val lists = data["choices"]["choiceDefinitions"].list.associate { it["id"].text to it["options"].list }
        val chosen = data["choices"][group].list.mapNotNull { c ->
            val v = c["optionValue"].int ?: return@mapNotNull null
            lists["${c["componentTypeId"].text}-${c["type"].text}"]?.find { it["id"].int == v }?.get("label").text
        }
        return chosen + data["options"][group].list.mapNotNull { it["definition"]["name"].text }
    }

    // ---- Modifiers ----

    /** Class features and species traits from a later level don't count yet. */
    private val tooEarly: Set<String> = (ddbClass["classFeatures"].list + data["race"]["racialTraits"].list).map { it["definition"] }
        .filter { (it["requiredLevel"].int ?: 0) > level }.mapNotNull { it["id"].text }.toSet()

    private val allMods = listOf("race", "class", "background", "feat").flatMap { data["modifiers"][it].list }.filter { it["componentId"].text !in tooEarly }
    /** The ones that always apply, without a condition in words. */
    private val ownMods = allMods.filter { it["restriction"].text == null }
    /** Only items that are worn, and attuned when they need it. */
    private val itemMods: List<JsonElement> = data["inventory"].list.filter { i ->
        val d = i["definition"]
        i["equipped"].yes && (!d["canAttune"].yes || i["isAttuned"].yes)
    }.flatMap { it["definition"]["grantedModifiers"].list }.filter { it["restriction"].text == null }

    private fun List<JsonElement>.of(type: String, sub: String) = filter { it["type"].text == type && it["subType"].text == sub }
    private fun value(m: JsonElement): Int = m["value"].int ?: m["fixedValue"].int ?: 0

    private fun abilities(): Map<String, Int> = ABILITIES.withIndex().associate { (i, k) ->
        fun stat(list: String) = data[list].list.find { it["id"].int == i + 1 }["value"].int
        val sub = ABILITY_NAME.getValue(k).lowercase() + "-score"
        fun set(m: List<JsonElement>) = m.of("set", sub).maxOfOrNull(::value) ?: 0
        // Score increases can carry a note such as "Maximum of 30": they count, up to that maximum
        val bonuses = allMods.of("bonus", sub)
        val cap = bonuses.mapNotNull { m -> m["restriction"].text?.let { Regex("(?i)maximum (?:is now|of) (\\d+)").find(it) }?.groupValues?.get(1)?.toInt() }.maxOrNull() ?: 20
        val base = minOf(maxOf(20, cap), (stat("stats") ?: 10) + bonuses.sumOf(::value)) + (stat("bonusStats") ?: 0)
        val own = maxOf(base, set(ownMods))
        val worn = maxOf(own + itemMods.of("bonus", sub).sumOf(::value), set(itemMods))
        val v = stat("overrideStats")?.takeIf { it > 0 } ?: worn
        if (v == worn && worn != own) notes += "${ABILITY_NAME[k]} is $worn because of an item you wear. The app doesn't change it when you take the item off."
        k to v
    }

    private fun hp(con: Int): Hp {
        val perLevel = (ownMods + itemMods).of("bonus", "hit-points-per-level").sumOf(::value)
        val flat = (ownMods + itemMods).of("bonus", "hit-points").sumOf(::value)
        val max = data["overrideHitPoints"].int?.takeIf { it > 0 }
            ?: ((data["baseHitPoints"].int ?: 0) + (mod(con) + perLevel) * level + flat)
        val bonus = (data["bonusHitPoints"].int ?: 0)
        val hp = Hp(max = maxOf(1, max), temp = maxOf(0, data["temporaryHitPoints"].int ?: 0), bonus = bonus)
        return hp.copy(current = (hp.total - (data["removedHitPoints"].int ?: 0)).coerceIn(0, maxOf(0, hp.total)))
    }

    // ---- Species, background, feats ----

    private fun race(): Pair<String, String?> {
        val full = data["race"]["fullName"].text ?: data["race"]["baseRaceName"].text ?: ""
        val r = listOf(full, data["race"]["baseRaceName"].text, data["race"]["baseName"].text).firstNotNullOfOrNull { n -> rules.races.named(n) { it.name } }
            ?: rules.races.filter { mentions(full, it.name) }.maxByOrNull { it.name.length }
        if (r == null) { notes += "Species not in the app: $full. Its traits and speed are missing."; return full to null }
        val labels = picks("race") + full
        val lineage = r.lineageTrait?.lineage?.sortedByDescending { it.name.length }?.find { l -> labels.any { mentions(it, l.name) } }
        if (r.lineageTrait != null && lineage == null) notes += "Choose your ${r.lineageTrait!!.name} on the Features tab."
        return r.name to lineage?.id
    }

    private fun background(): String? {
        val name = data["background"]["definition"]["name"].text ?: data["background"]["customBackground"]["name"].text ?: return null
        return (rules.backgrounds.named(name) { it.name }?.name) ?: name.also { notes += "Background not in the app: $name. Only its name is kept." }
    }

    /** D&D Beyond's id of a feat -> the app's feat. */
    private val feats: List<Pair<String?, Feat>> = data["feats"].list.mapNotNull { f ->
        val d = f["definition"]
        val name = d["name"].text ?: return@mapNotNull null
        val found = rules.feats.named(name) { it.name }
            // "Magic Initiate" with the class as a choice
            ?: rules.feats.filter { norm(it.name.substringBefore(" (")) == norm(name) && "(" in it.name }
                .find { o -> picks("feat").any { mentions(it, o.name.substringAfter("(").removeSuffix(")")) } }
        if (found == null) {
            // Ability score increases of a background or species are feats behind the scenes
            val hidden = d["categories"].list.any { it["tagName"].text in setOf("__INITIAL_ASI", "__DISGUISE_FEAT") }
            if (!hidden && rules.option(name)?.type != "fightingStyle" && !Regex("Ability Score( Improvement)?s$").containsMatchIn(name)) notes += "Feat not in the app: $name."
            null
        } else d["id"].text to found
    }

    // ---- Skills and saves ----

    private val customSkills: Map<String, Int> = data["characterValues"].list.filter { it["typeId"].int == CUSTOM_SKILL }
        .mapNotNull { v -> DDB_SKILLS[v["valueId"].int]?.let { s -> s to (v["value"].int ?: 0) } }.toMap()

    private fun skills(type: String, from: List<JsonElement>, custom: Set<Int>): List<String> {
        val subs = from.filter { it["type"].text == type }.mapNotNull { it["subType"].text?.let(::norm) }.toSet()
        return rules.skillNames.filter { s -> customSkills[s]?.let { it in custom } ?: (norm(s) in subs) }
    }

    // ---- Spells ----

    private fun spellName(e: JsonElement): String? = e["definition"]["name"].text
    private val unknownSpells = linkedSetOf<String>()
    private fun spell(e: JsonElement): Spell? =
        rules.spells.named(spellName(e)) { it.name }.also { if (it == null) spellName(e)?.let(unknownSpells::add) }

    private val classSpells = data["classSpells"].list.flatMap { it["spells"].list }.mapNotNull { e -> spell(e)?.let { it to e } }
    /** Spells from feats, the species and class features. */
    private val extraSpells = listOf("feat", "race", "class").flatMap { data["spells"][it].list }.mapNotNull { e -> spell(e)?.let { it to e } }

    /** Fill the spell picks of feats and features (Magic Initiate) with what D&D Beyond lists for that feat. */
    private fun featureSpells(s: SheetInfo): Map<String, List<String>> = s.spellChoices.associate { src ->
        val sc = src.spellChoice
        val ids = feats.filter { it.second.name == src.name }.map { it.first }
        val granted = rules.feat(src.name)?.spells ?: emptyList()
        val from = extraSpells.filter { (sp, e) -> sp.name !in granted && (ids.isEmpty() || e["componentId"].text in ids) }.map { it.first }.distinct()
        sc.key to sc.picks.flatMap { p -> from.filter { it.level == p.level && s.fits(sc, it) }.take(p.count) }.map { it.name }
    }.filterValues { it.isNotEmpty() }

    // ---- Items ----

    private fun itemName(name: String): String {
        val plus = Regex("^(.*), (\\+\\d)$").find(name)?.destructured?.let { (n, p) -> "$p $n" }
        val turned = Regex("^([^,]+), ([^,+]+)$").find(name)?.destructured?.let { (a, b) -> "$b $a" }
        for (n in listOfNotNull(name, "$name Armor", plus, turned)) rules.items.named(n) { it.name }?.let { return it.name }
        return name
    }

    /** The flat bonuses of an item the app doesn't have. */
    private fun bonus(d: JsonElement?): ItemBonus? {
        val m = d["grantedModifiers"].list.filter { it["restriction"].text == null }
        fun sum(sub: String) = m.of("bonus", sub).sumOf(::value)
        return ItemBonus(sum("armor-class"), sum("saving-throws"), sum("spell-attacks"), sum("spell-save-dc")).takeIf { it != ItemBonus() }
            ?.copy(attunement = d["canAttune"].yes)
    }

    private fun inventory(): List<Item> = data["inventory"].list.mapNotNull { i ->
        val d = i["definition"]
        val custom = data["characterValues"].list.find { v -> v["typeId"].int == CUSTOM_NAME && v["valueId"].text == i["id"].text }["value"].text
        val name = d["name"].text ?: return@mapNotNull null
        val known = itemName(name)
        val qty = i["quantity"].int ?: 1
        if (qty <= 0 && d["bundleSize"].int != 0) return@mapNotNull null // used up
        val bonus = if (rules.item(known) == null) bonus(d) else null
        if (i["equipped"].yes && rules.item(known) == null && d["armorClass"].int != null) notes += "$name isn't in the app, so its Armor Class isn't counted."
        val uses = i["limitedUse"]
        val charges = uses["maxUses"].int?.takeIf { it in 1..100 }?.let { max ->
            // 1: short rest, 2: long rest; dawn and anything else count as a long rest
            ItemCharges(max, if (uses["resetType"].text in setOf("1", "Short Rest")) RESET_SHORT else RESET_LONG)
        }
        val ownCharges = rules.item(known)?.chargesInfo()
        val focus = Regex("focus|holy symbol", RegexOption.IGNORE_CASE).containsMatchIn(listOfNotNull(d["type"].text, d["subType"].text, d["filterType"].text).joinToString())
        // A bundle (20 arrows) has the weight of all of it
        Item(newId(), if (custom != null && rules.item(known) == null) custom else known, maxOf(1, qty),
            (d["weight"].num ?: 0.0) / maxOf(1, d["bundleSize"].int ?: 1), equipped = i["equipped"].yes, attuned = i["isAttuned"].yes, bonus = bonus, focus = focus,
            charges = charges.takeIf { ownCharges == null }, chargesUsed = (uses["numberUsed"].int ?: 0).coerceIn(0, (ownCharges ?: charges)?.max ?: 0))
    } + data["customItems"].list.mapNotNull { i ->
        Item(newId(), i["name"].text ?: return@mapNotNull null, maxOf(1, i["quantity"].int ?: 1), i["weight"].num ?: 0.0)
    }

    private fun coins(k: String) = maxOf(0, data["currencies"][k].int ?: 0)

    fun read(): DdbImport {
        if (ddbClass["definition"]["sources"].list.mapNotNull { it["sourceId"].int }.let { s -> s.isNotEmpty() && s.all { it < FIRST_2024_SOURCE } })
            notes += "This is the 2014 version of the ${cls.name}. The app uses the 2024 rules, so features and spells can differ."
        if (level > cls.maxLevel) notes += "The app goes up to level ${cls.maxLevel}."

        val abilities = abilities()
        val (race, lineage) = race()
        val subName = ddbClass["subclassDefinition"]["name"].text
        val sub = subName?.let { n ->
            cls.subclasses.entries.find { norm(it.value.name) == norm(n) }
                ?: cls.subclasses.entries.find { (id, s) -> mentions(n, id) || mentions(n, s.name.removeSuffix(" Domain")) }
        }
        if (subName != null && sub == null) notes += "Subclass not in the app: $subName. Its features and spells are missing."
        else if (subName == null && level >= (cls.subclassLevel ?: 99)) notes += "No subclass was chosen on D&D Beyond."

        val swap = feats.find { it.second.swapExpertise }
        val (swapMods, otherMods) = ownMods.partition { swap != null && it["type"].text == "expertise" && it["componentId"].text == swap.first }
        val swapped = skills("expertise", swapMods, emptySet()).firstOrNull()
        val saves = ABILITIES.withIndex().filter { (i, k) ->
            data["characterValues"].list.find { it["typeId"].int == CUSTOM_SAVE && it["valueId"].int == i + 1 }?.get("value").int?.takeIf { it > 0 }?.let { it != CUSTOM_NONE }
                ?: ownMods.of("proficiency", ABILITY_NAME.getValue(k).lowercase() + "-saving-throws").isNotEmpty()
        }.map { it.value }
        val slots = (if (cls.pact) data["pactMagic"] else data["spellSlots"]).list.mapNotNull { s -> s["level"].int?.let { it to (s["used"].int ?: 0) } }.toMap()

        var c = Character(
            id = newId(), name = data["name"].text ?: "Imported character", race = race, cls = cls.id, background = background(), subclass = sub?.key,
            level = minOf(level, cls.maxLevel), abilities = abilities, hp = hp(abilities.getValue("con")), feats = feats.map { it.second.name },
            skills = skills("proficiency", ownMods, setOf(CUSTOM_PROFICIENT, CUSTOM_EXPERT)).let { p -> (p + skills("expertise", ownMods, setOf(CUSTOM_EXPERT))).distinct() },
            expertise = skills("expertise", otherMods, setOf(CUSTOM_EXPERT)),
            currency = Wallet(pp = coins("pp"), gp = coins("gp"), ep = coins("ep"), sp = coins("sp"), cp = coins("cp")),
            inventory = inventory(), lineage = lineage, heroicInspiration = data["inspiration"].yes,
            saveProficiencies = saves - cls.saveProficiencies.toSet(),
            hitDiceUsed = (ddbClass["hitDiceUsed"].int ?: 0).coerceIn(0, level),
            deathSaves = DeathSaves(),
            ddbId = data["id"].text,
        )
        if (customSkills.values.any { it != CUSTOM_NONE && it != CUSTOM_PROFICIENT && it != CUSTOM_EXPERT }) notes += "Half proficiency in a skill isn't supported."

        // Picks inside features (Divine Order), then everything that depends on which features there are
        val labels = picks("class") + picks("race") + picks("feat")
        // A Fighting Style is a feat on D&D Beyond
        val names = (labels + data["feats"].list.mapNotNull { it["definition"]["name"].text }).map { norm(it.substringBefore(" (")) }
        repeat(2) { // twice: some options need another one
            c = c.copy(picks = SheetInfo(rules, c).pickGroups.associate { g -> g.type to g.options.filter { norm(it.name) in names }.map { it.name }.take(g.count) }.filterValues { it.isNotEmpty() })
        }
        val known = SheetInfo(rules, c).allFeatures.filter { it.options != null }
        c = c.copy(featureOptions = known.mapNotNull { f -> f.options!!.find { o -> labels.any { norm(it) == norm(o.name) } }?.let { (f.optionOf ?: f.name) to it.name } }.toMap() +
            listOfNotNull(swap?.let { s -> swapped?.let { s.second.name to it } }))
        c = c.copy(featureSpells = featureSpells(SheetInfo(rules, c)))
        val given = SheetInfo(rules, c).alwaysPrepared.toSet()
        val own = classSpells.filter { (s, _) -> s.name !in given }
        val levelled = own.filter { (s, _) -> s.level > 0 }
        c = c.copy(
            // Cantrips a feature gives that the app doesn't know about are kept as ordinary cantrips
            cantrips = (own.map { it.first } + extraSpells.map { it.first }).filter { it.level == 0 && it.name !in given }.map { it.name }.distinct(),
            spellbook = if (cls.spellbook) levelled.map { it.first.name }.distinct() else emptyList(),
            prepared = levelled.filter { (_, e) -> e["prepared"].yes || (!cls.spellbook && (e["countsAsKnownSpell"].yes || e["alwaysPrepared"].yes)) }.map { it.first.name }.distinct(),
        )
        val s = SheetInfo(rules, c)
        c = c.copy(slotsUsed = s.slots.mapIndexed { i, max -> (slots[i + 1] ?: 0).coerceIn(0, max) })
        c = used(s, c)
        c = conditions(c)

        val lost = extraSpells.map { it.first }.filter { it.level > 0 && it.name !in given && it.name !in c.prepared && it.name !in c.spellbook }.map { it.name }.distinct()
        if (lost.isNotEmpty()) notes += "Extra spells the app can't link to a feature: ${lost.joinToString()}."
        if (unknownSpells.isNotEmpty()) notes += "Spells not in the app: ${unknownSpells.joinToString()}."
        for (g in s.pickGroups) if (g.open > 0) notes += "Choose ${g.open} for ${g.label} on the Abilities tab."
        for (f in s.openChoices) notes += "Choose your ${f.name} on the sheet."
        for (p in s.openSpellPicks) notes += "Choose ${p.count} ${if (p.level == 0) "cantrip(s)" else "level ${p.level} spell(s)"} for ${p.source} on the sheet."
        s.race?.lineageTrait?.let { if (lineage == null && notes.none { n -> it.name in n }) notes += "Choose your ${it.name} on the Features tab." }
        return DdbImport(c, notes.distinct(), ddbPictureUrl(data["decorations"]["avatarUrl"].text))
    }

    /** Uses already spent: limited features by name, Arcane Recovery and free casts. */
    private fun used(s: SheetInfo, c: Character): Character {
        val spent = listOf("class", "race", "feat", "background").flatMap { data["actions"][it].list }
            .mapNotNull { a -> a["limitedUse"]["numberUsed"].int?.takeIf { it > 0 }?.let { n -> norm(a["name"].text ?: "") to n } }.toMap()
        val counts = s.features.filter { it.max > 0 && it.pool == null }
            .mapNotNull { f -> spent[norm(f.baseName)]?.let { f.useKey to minOf(it, f.max) } }.toMap()
        val free = extraSpells.filter { (_, e) -> (e["limitedUse"]["numberUsed"].int ?: 0) > 0 }
            .mapNotNull { (sp, _) -> s.freeCasts[sp.name]?.takeIf { it.mode != "atWill" }?.key(sp.name) }
        val recovery = if (norm("Arcane Recovery") in spent && s.features.any { it.action == "arcaneRecovery" }) listOf("arcaneRecovery") else emptyList()
        return c.copy(featureCounts = counts, featureUses = (free + recovery).associateWith { true })
    }

    private fun conditions(c: Character): Character {
        var r = c
        for (x in data["conditions"].list) {
            val e = DDB_CONDITIONS.getOrNull((x["id"].int ?: 0) - 1)?.let(rules::effect) ?: continue
            r = r.addEffect(e)
            if (e.levels > 0) r = r.copy(conditions = r.conditions + (e.id to (x["level"].int ?: 1).coerceIn(1, e.levels)))
        }
        if (r.hp.current == 0) {
            rules.effect("unconscious")?.let { r = r.addEffect(it) }
            val d = data["deathSaves"]
            r = r.copy(deathSaves = DeathSaves(successes = (d["successCount"].int ?: 0).coerceIn(0, 3), failures = (d["failCount"].int ?: 0).coerceIn(0, 3), stable = d["isStabilized"].yes))
        }
        return r
    }
}
