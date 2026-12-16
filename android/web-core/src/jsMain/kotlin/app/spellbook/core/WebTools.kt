package app.spellbook.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// What the React app calls is in the Web*.kt files. It gets plain JavaScript objects: records as their own JSON, and
// everything the rules work out already filled in. Characters go in and come out as the JSON that is saved.

internal val WebJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

internal inline fun <reified T> T.js(): dynamic = JSON.parse<dynamic>(WebJson.encodeToString(this))
internal inline fun <reified T> read(v: dynamic): T = WebJson.decodeFromString<T>(JSON.stringify(v))

internal fun obj(vararg p: Pair<String, Any?>): dynamic {
    val o = js("({})")
    for ((k, v) in p) o[k] = v
    return o
}

/** [o] with more fields. */
internal fun more(o: dynamic, vararg p: Pair<String, Any?>): dynamic {
    for ((k, v) in p) o[k] = v
    return o
}
internal fun <T> Iterable<T>.arr(f: (T) -> Any?): Array<Any?> = map(f).toTypedArray()
internal fun Iterable<String>.arr(): Array<String> = toList().toTypedArray()

internal fun character(v: dynamic): Character = normalizeChar(read<Character>(v))

internal fun D20Mod.web(): dynamic = more(js(), "extra" to extra)
internal fun DiceExpr.web(): dynamic = more(js(), "text" to toString())
internal fun RollResult.web(): dynamic = more(js(), "total" to total, "d20" to d20, "crit" to crit, "fumble" to fumble)

// ---- Small things that need no rules ----

@JsExport
fun signedText(n: Int): String = signed(n)

@JsExport
val constants: dynamic = obj(
    "abilities" to ABILITIES.arr { obj("key" to it, "name" to ABILITY_NAME[it]) },
    "damageTypes" to DAMAGE_TYPES.arr(),
    "coins" to Coin.entries.arr { obj("key" to it.key, "name" to it.label) },
    "maxAttuned" to MAX_ATTUNED,
    "maxQr" to MAX_QR,
    "initiative" to INITIATIVE,
    "kinds" to HomebrewKind.entries.arr { k ->
        obj("id" to k.name, "label" to k.label, "plural" to k.plural, "steps" to k.steps.arr { obj("id" to it.name, "title" to it.title) })
    },
    "itemTypes" to ITEM_TYPES.arr(),
    "weaponProperties" to WEAPON_PROPERTIES.arr(),
    "weaponGroups" to WEAPON_GROUPS.arr(),
    "armourGroups" to ARMOUR_GROUPS.arr(),
    "tests" to TEST_TOKENS.arr { obj("key" to it, "name" to testName(it)) },
    "bonusTypes" to BonusType.entries.arr { obj("id" to it.name, "label" to it.label, "target" to it.target.name, "amount" to it.amount) },
)

/** Rolls [text] ("2d6 + 1"). */
@JsExport
fun rollText(label: String, text: String): dynamic = Dice.roll(label, Dice.parse(text)).web()

/** Rolls dice from a sheet; [crit] doubles them. */
@JsExport
fun rollDice(label: String, expr: dynamic, crit: Boolean): dynamic {
    val e = read<DiceExpr>(expr)
    return Dice.roll(if (crit) "$label (critical)" else label, if (crit) e.doubled() else e).web()
}

/** A D20 Test. [bonus] already has the flat part of [mod]. */
@JsExport
fun rollD20(label: String, bonus: Int, mod: dynamic): dynamic {
    val m: D20Mod = if (mod == null) D20Mod() else read(mod)
    return (if (m.autoFail) RollResult("$label: automatic failure", emptyList(), 0, "auto-fail") else Dice.d20(label, bonus, m.dice, m.adv, m.dis)).web()
}

/** The drawing of a die in a 1 x 1 box. */
@JsExport
fun dieOutline(sides: Int): dynamic {
    val s = dieShape(sides)
    fun p(x: DiePoint): Any? = arrayOf(x.first, x.second)
    return obj("outline" to s.outline.arr { p(it) }, "edges" to s.edges.arr { (a, b) -> arrayOf(p(a), p(b)) }, "textY" to s.textY, "textSize" to s.textSize)
}

// ---- Coins ----

private fun wallet(v: dynamic): Wallet = read(v)
private fun coin(k: String) = Coin.entries.first { it.key == k }

@JsExport
fun walletValue(w: dynamic): Int = totalCp(wallet(w))

@JsExport
fun walletText(w: dynamic): String = shownWallet(wallet(w))

@JsExport
fun gpText(cp: Int): String = fmtGp(cp)

@JsExport
fun gainCoins(w: dynamic, n: Int, coin: String): dynamic = gain(wallet(w), n, coin(coin)).js()

/** The purse after paying [cp] copper, or null without enough money. */
@JsExport
fun payCoins(w: dynamic, cp: Int): dynamic = pay(wallet(w), cp)?.js()

@JsExport
fun payIn(w: dynamic, n: Int, coin: String): dynamic = pay(wallet(w), n * coin(coin).cp)?.js()

@JsExport
fun convertCoins(w: dynamic, from: String, to: String, n: Int): dynamic = convert(wallet(w), coin(from), coin(to), n)?.js()

@JsExport
fun tidyCoins(w: dynamic): dynamic = consolidate(wallet(w)).js()
