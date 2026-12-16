package app.spellbook.core

// What can follow a D20 Test: Dark Gift drawbacks after a natural 1, and rerolling Initiative.

/** Effect `kind` of a drawback: only listed for characters who have it. */
const val DRAWBACK = "drawback"
/** Effects that a class feature puts on you (Rage): only offered to characters with that feature. */
const val FEATURE_EFFECT = "feature"

/** Label of an Initiative roll; a reroll gets another one, so it isn't offered twice. */
const val INITIATIVE = "Initiative"

val SheetInfo.drawbackDc: Int get() = 13 + pb
val SheetInfo.drawbacks: List<SheetFeature> get() = features.filter { it.drawback != null }

/** Drawbacks to save against after [r]: a natural 1 on the d20 that counts. At 0 HP there is nothing to lose. */
fun SheetInfo.drawbacksAfter(r: RollResult): List<SheetFeature> = 
    if (r.fumble && char.hp.current > 0) drawbacks.filter { it.drawback?.trigger == null } else emptyList()

/** The save against drawback [f] came to [total]: failing puts its effect on you. */
fun SheetInfo.drawbackSave(f: SheetFeature, total: Int): Character = if (total >= drawbackDc) char else failDrawback(f)

/** The spell failing drawback [f] casts for you, while its free cast is left (Involuntary Change). */
fun SheetInfo.drawbackSpell(f: SheetFeature): Spell? = f.drawback?.castFree?.let(::spell)?.takeIf(::canCastFree)

/** Active effects you save against again on "damage" or at the "turnEnd". */
fun SheetInfo.repeatSaves(on: String): List<Effect> = effects.filter { it.id in char.conditions && it.repeatSave?.on == on }

/** The effect of drawback [f] on you; one that incapacitates ends concentration. */
fun SheetInfo.failDrawback(f: SheetFeature): Character {
    drawbackSpell(f)?.let { return char.castFree(this, it).afterCast(rules, it, applyToSelf = true, concentrate = !freeWithoutConcentration(it)) }
    val e = f.drawback?.let { rules.effect(it.effect) } ?: return char
    val c = char.addEffect(e)
    return if (c.concentration != null && SheetInfo(rules, c).incapacitated) c.endConcentration(rules) else c
}

/** The feature that lets you reroll [r], an Initiative roll with a low d20 (Hypervigilance), or null. */
fun SheetInfo.initiativeReroll(r: RollResult): Feature? =
    if (r.label != INITIATIVE) null else r.d20?.let { d -> allFeatures.find { it.initiativeReroll >= d } }
