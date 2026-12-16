package app.spellbook.core

import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

// Sharing homebrew as text: "SPELLBOOK1:" + base64url(checksum + deflated JSON) + ".". The same text goes in a file or
// a QR code. Nothing in it says who made it. The reasons are in docs/HOMEBREW_SHARING.md.

const val SHARE_VERSION = 1
/** The longest code that still makes a QR code a phone can read. */
const val MAX_QR = 2300
private const val MAX_CODE = 2_000_000
private const val MAX_JSON = 4_000_000
private const val MAX_RECORDS = 300

@Serializable
private data class SharePack(val records: List<Homebrew> = emptyList())

/** The message is meant for the player. */
class ShareException(message: String) : Exception(message)

private fun checksum(b: ByteArray, from: Int = 0): ByteArray {
    val v = CRC32().apply { update(b, from, b.size - from) }.value
    return ByteArray(4) { i -> (v shr (24 - 8 * i)).toByte() }
}

fun shareCode(list: List<Homebrew>): String {
    val json = HomebrewJson.encodeToString(SharePack.serializer(), SharePack(list)).toByteArray(Charsets.UTF_8)
    val d = Deflater(9, true)
    d.setInput(json)
    d.finish()
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (!d.finished()) out.write(buf, 0, d.deflate(buf))
    d.end()
    val packed = out.toByteArray()
    return "SPELLBOOK$SHARE_VERSION:" + Base64.getUrlEncoder().withoutPadding().encodeToString(checksum(packed) + packed) + "."
}

/**
 * Reads a code, also from the middle of a message and with line breaks in it. The result is cleaned: only what the
 * builder can make, with the sizes limited. Throws [ShareException] with a message for the player.
 */
fun readShareCode(text: String): List<Homebrew> {
    if (text.length > MAX_CODE) throw ShareException("This is too long to be a homebrew code.")
    val start = Regex("SPELLBOOK(\\d{1,4}):").find(text) ?: throw ShareException("There is no homebrew code here. A code starts with SPELLBOOK$SHARE_VERSION:")
    if (start.groupValues[1].toInt() > SHARE_VERSION) throw ShareException("This code was made with a newer version of the app. Update the app to use it.")
    fun incomplete() = ShareException("This code is incomplete or changed. Copy all of it, up to and including the dot at the end.")
    val end = text.indexOf('.', start.range.last).takeIf { it > 0 } ?: throw incomplete()
    val body = text.substring(start.range.last + 1, end).filterNot { it.isWhitespace() }
    val bytes = runCatching { Base64.getUrlDecoder().decode(body) }.getOrNull() ?: throw incomplete()
    if (bytes.size < 5 || !bytes.copyOf(4).contentEquals(checksum(bytes, 4))) throw incomplete()
    val out = ByteArrayOutputStream()
    val inf = Inflater(true)
    try {
        inf.setInput(bytes, 4, bytes.size - 4)
        val buf = ByteArray(8192)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw incomplete()
            out.write(buf, 0, n)
            if (out.size() > MAX_JSON) throw ShareException("This code holds too much.")
        }
    } catch (e: DataFormatException) {
        throw incomplete()
    } finally {
        inf.end()
    }
    val pack = runCatching { HomebrewJson.decodeFromString(SharePack.serializer(), String(out.toByteArray(), Charsets.UTF_8)) }.getOrNull() ?: throw ShareException("The app can't read this code.")
    if (pack.records.size > MAX_RECORDS) throw ShareException("This code holds too much.")
    return pack.records.filter { !it.broken && isSafeId(it.id) }.distinctBy { it.id }.map { it.cleaned() }.ifEmpty { throw ShareException("There is nothing in this code.") }
}

// ---- Cleaning: unknown parts left out, texts limited. Numbers out of range are caught by Homebrew.problem. ----

val WEAPON_GROUPS = listOf("simple", "martial")
val ARMOUR_GROUPS = listOf("light", "medium", "heavy", "shield")

private fun String.cut(n: Int = 200) = filter { it == '\n' || !it.isISOControl() }.take(n)
private fun List<String>.cut(n: Int = 60) = take(n).map { it.cut(100) }
private fun List<String>.types() = filter { it in DAMAGE_TYPES || it == "all" }.distinct()
private fun List<String>.tests() = filter { it in TEST_TOKENS || it == "attackedBy" }.distinct()
private fun String?.abilityOrNull() = takeIf { it in ABILITIES }

private fun Bonuses.cleaned() = copy(saves = saves.filterKeys { it in ABILITIES || it == "all" }, skills = skills.entries.take(30).associate { it.key.cut() to it.value },
    abilities = abilities.filterKeys { it in ABILITIES }, abilityMin = abilityMin.filterKeys { it in ABILITIES }, adv = adv.tests(), dis = dis.tests())

private fun Feature.cleaned() = Feature(
    name = name.cut(), text = text?.cut(MAX_TEXT + 1), limit = limit?.takeIf { it == RESET_LONG || it == RESET_SHORT },
    count = count?.takeIf { it.content == "pb" || it.content in ABILITIES || it.content.toIntOrNull() != null },
    rolls = rolls.take(8).map { r -> FeatureRoll(r.label.cut(), r.dice.entries.take(20).associate { it.key to it.value.cut(40) },
        add = r.add?.takeIf { it in ABILITIES || it == "pb" || it == "level" }, type = r.type.cut(), heal = r.heal, save = r.save.abilityOrNull()) },
    spells = spells.cut(), spellsFree = spellsFree?.takeIf { it == "longRest" || it == "shortRest" },
    proficiencies = proficiencies?.let { p -> Proficiencies(p.weapons.filter { it in WEAPON_GROUPS }, p.armor.filter { it in ARMOUR_GROUPS }) },
    resist = resist.types(), immune = immune.types(), vulnerable = vulnerable.types(), hpPerLevel = hpPerLevel,
    save = save?.takeIf { it.ability in ABILITIES && it.dc in ABILITIES }, bonuses = bonuses?.cleaned(),
    skills = skills.cut(), expertise = expertise.cut(), saves = saves.filter { it in ABILITIES },
    skillGrant = skillGrant?.let { Choice("skills", it.count.coerceIn(0, 6), it.from) }, featGrant = featGrant?.let { FeatGrant(true, 1) },
    restPrompt = restPrompt.take(4).filter { it.rest == RESET_LONG || it.rest == RESET_SHORT }.map { RestPrompt(it.rest, it.text.cut(500)) },
)

private fun Spell.cleaned() = Spell(
    name.cut(), level, school.cut(), ritual, time.cut(), range.cut(), components.cut(500), duration.cut(), concentration, text.cut(MAX_TEXT + 1), higher.cut(MAX_TEXT), classes.cut(),
    dice = dice?.let { it.copy(save = it.save.abilityOrNull(), damage = it.damage.cut(40), type = it.type.cut(), perLevel = it.perLevel.cut(40)) },
    materials = materials.take(4).filter { it.gp in 0.0..1e7 && it.count in 1..20 }.map { it.copy(what = it.what.cut(), also = emptyList()) },
    effect = effect?.let { e -> Effect("", "", text = e.text.cut(1000), ac = e.ac, speed = e.speed, attackDice = e.attackDice?.cut(20), saveDice = e.saveDice?.cut(20), adv = e.adv.tests(),
        dis = e.dis.tests(), resist = e.resist.types(), self = e.self) },
)

private fun Equipment.cleaned() = Equipment(
    name.cut(), category.cut(), costGp, cost.cut(), weight, damage?.cut(), properties?.cut(), ac?.cut(), armorBase, dexMax, shieldBonus, strength, stealthDisadvantage, text.cut(MAX_TEXT + 1),
    weaponType?.takeIf { it in WEAPON_GROUPS }, armorType?.takeIf { it in ARMOUR_GROUPS }, rarity?.cut(), attunement,
    weaponBonus = weaponBonus, bonuses = bonuses?.cleaned(), charges = charges, focus = focus, resist = resist.types(), immune = immune.types(), vulnerable = vulnerable.types(),
)

private fun ClassDef.cleaned() = ClassDef(
    name = name.cut(), hitDie = hitDie, spellAbility = spellAbility.abilityOrNull() ?: "int", spellbook = spellbook, saveProficiencies = saveProficiencies.filter { it in ABILITIES },
    skillChoices = skillChoices?.let { Choice("skills", it.count.coerceIn(0, 8), it.from) }, asiLevels = listOf(4, 8, 12, 16, 19), subclassLevel = 3, features = features,
    abilityPriority = abilityPriority.filter { it in ABILITIES }.distinct(), weapons = weapons.filter { it in WEAPON_GROUPS }, armor = armor.filter { it in ARMOUR_GROUPS }, equipment = equipment?.cut(2000),
    casting = casting?.let { Casting(it.kind.takeIf { k -> k == CAST_FULL || k == CAST_HALF } ?: CAST_NONE, it.cantrips.coerceIn(0, 6)) }, spellList = spellList.cut(), extraSpells = extraSpells.cut(400),
)

private fun Homebrew.cleaned(): Homebrew = withFeatures(allFeatures.filter { it.first in 1..20 }.take(100).map { (l, f) -> l to f.cleaned() }).run { copy(
    of = of?.takeIf(::isSafeId),
    spell = spell?.cleaned(),
    item = item?.cleaned(),
    feat = feat?.let { f -> Feat(f.name.cut(), f.minLevel, f.origin, repeatable = f.repeatable, text = f.text.cut(MAX_TEXT + 1), prerequisite = f.prerequisite?.cut(),
        abilityIncrease = f.abilityIncrease?.let { AbilityIncrease(it.amount.coerceIn(1, 2), it.from, it.max.coerceIn(20, 30)) }, benefits = f.benefits) },
    background = background?.let { b -> Background(b.name.cut(), b.abilities.filter { it in ABILITIES }, b.feat.cut(), null, b.skills.cut(), b.tool?.cut(), b.equipment?.cut(2000)) },
    species = species?.let { r -> Race(r.name.cut(), r.size.cut(), r.speed, r.traits) },
    cls = cls?.cleaned(),
    subclass = subclass?.let { s -> Subclass(s.name.cut(), s.features, s.spells.filterKeys { it in 1..20 }.mapValues { it.value.cut() }, s.note?.cut()) },
) }

// ---- Adding what was shared ----

enum class Incoming { NEW, SAME, CHANGED, NAME_TAKEN }
enum class Resolve(val label: String) { REPLACE("Replace mine"), KEEP_BOTH("Keep both"), SKIP("Skip") }

/** One shared thing compared with what is here. [old]: the version here. [problem]: why it can't be added. */
data class IncomingItem(val record: Homebrew, val state: Incoming, val old: Homebrew?, val problem: String?) {
    /** What the player can do with it; empty when there is nothing to choose. */
    val choices: List<Resolve> get() = when (state) {
        Incoming.CHANGED -> Resolve.entries
        Incoming.NAME_TAKEN -> listOf(Resolve.KEEP_BOTH, Resolve.SKIP)
        else -> emptyList()
    }
}

/** [rules]: everything in the app, without homebrew. */
fun compareIncoming(list: List<Homebrew>, rules: Rules, mine: List<Homebrew>): List<IncomingItem> {
    val others = mine.filter { m -> list.none { it.id == m.id } } + list
    val context = rules.withHomebrew(others)
    return list.map { h ->
        val old = mine.find { it.id == h.id && it.kind == h.kind }
        val state = when {
            old == h -> Incoming.SAME
            old != null -> Incoming.CHANGED
            nameTaken(h, h.name, rules, mine) -> Incoming.NAME_TAKEN
            else -> Incoming.NEW
        }
        val lost = if (h.subclass != null && h.of !in context.classes) "The class it belongs to isn't in the app." else null
        // A taken name is no problem here: it gets another one
        IncomingItem(h, state, old, lost ?: h.kind.steps.firstNotNullOfOrNull { h.problem(it, context, others, checkName = false) })
    }
}

/**
 * The records to save. [resolve] by record id for the ones that need it (default: keep both). Keeping both gives the new one
 * its own id and a name with a number, also where the other new ones mention it.
 */
fun resolveIncoming(items: List<IncomingItem>, resolve: Map<String, Resolve>, rules: Rules, mine: List<Homebrew>, newId: () -> String): List<Homebrew> {
    fun choice(i: IncomingItem) = if (i.choices.isEmpty()) null else resolve[i.record.id]?.takeIf { it in i.choices } ?: Resolve.KEEP_BOTH
    val wanted = items.filter { it.problem == null && it.state != Incoming.SAME && choice(it) != Resolve.SKIP }
    var out = wanted.map { it.record }
    for (i in wanted.filter { choice(it) == Resolve.KEEP_BOTH }) {
        val cur = out.first { it.id == i.record.id }
        val fresh = cur.copy(id = newId())
        val others = mine + out.filter { it.id != cur.id }
        val base = cur.name.take(MAX_NAME - 5)
        val name = generateSequence(2) { it + 1 }.map { "$base ($it)" }.first { !nameTaken(fresh, it, rules, others) }
        val renamed = fresh.withName(name)
        out = out.map { o -> if (o.id == cur.id) renamed else o.renamedUse(cur.kind, cur.name, name).let { if (it.of == cur.ruleId) it.copy(of = renamed.ruleId) else it } }
    }
    return out
}
