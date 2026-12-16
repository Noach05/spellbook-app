package app.spellbook.core

private fun economy(name: String?): Economy? = name?.let { n -> Economy.entries.first { it.name == n } }

/**
 * A character with everything the rules make of it, for the sheet. The functions return the changed character; nothing
 * is kept here. Features are pointed at by their place in [features].
 */
@JsExport
class Sheet internal constructor(private val book: RuleBook, internal val s: SheetInfo) {
    private val c = s.char
    private val rules = s.rules

    val character: dynamic = c.js()
    val className: String = s.cls.name
    val subclassName: String? = s.subclass?.name
    val level: Int = c.level
    val canLevelUp: Boolean = s.canLevelUp
    val maxLevel: Int = s.cls.maxLevel
    val hitDie: Int = s.cls.hitDie
    val pb: Int = s.pb

    val armourClass: Int = s.armourClass
    val armourSource: String = s.armourSource
    val speed: Int = s.speed
    val initiative: dynamic = obj("bonus" to s.initiative, "mod" to s.d20("initiative").copy(flat = 0).web())
    val hp: dynamic = more(c.hp.js(), "total" to c.hp.total)

    val abilities: Array<Any?> = ABILITIES.arr { k ->
        val check = s.d20("check", k)
        obj("key" to k, "name" to ABILITY_NAME[k], "score" to s.ability(k), "mod" to mod(s.ability(k)), "check" to mod(s.ability(k)) + check.flat, "checkMod" to check.web())
    }
    val saves: Array<Any?> = ABILITIES.arr { k ->
        obj("key" to k, "name" to ABILITY_NAME[k], "proficient" to s.saveProficient(k), "bonus" to s.saveBonus(k), "mod" to s.d20("save", k).web())
    }
    val skills: Array<Any?> = rules.skills.arr { sk ->
        obj("name" to sk.name, "ability" to sk.ability, "rank" to s.skillRank(sk.name), "bonus" to s.skillBonus(sk), "mod" to s.skillCheck(sk).web())
    }

    // ---- Features ----

    val features: Array<Any?> = s.features.withIndex().toList().arr { (i, f) -> feature(i, f) }

    private fun feature(i: Int, f: SheetFeature): dynamic {
        val always = s.ownFeatures.any { it.maxHealing == "always" }
        val rolls = f.rolls.filter { s.rollReady(it) }
        val rollDc = if (f.save == null) s.saveDc else s.featureDc(f.save!!)
        val restore = if (f.restoreSlot > 0 && s.usesLeft(f) < f.max) (f.restoreSlot..s.slots.size).filter { s.left(it - 1) > 0 } else emptyList()
        return obj(
            "i" to i, "name" to f.name, "baseName" to f.baseName, "source" to f.src, "book" to f.book, "uses" to f.uses, "text" to f.text, "action" to f.action,
            "limited" to f.limited, "limit" to f.limit, "pool" to f.pool, "unit" to f.unit, "cost" to f.costText, "doesSomething" to f.doesSomething,
            "effect" to f.effect?.let(rules::effect)?.let { obj("id" to it.id, "name" to it.name, "on" to s.hasEffect(it.id)) },
            "back" to s.restorePool(f)?.let { p -> obj("text" to "${f.restoreCost} × ${p.baseName}", "can" to (s.usesLeft(f) < f.max && s.usesLeft(p) >= f.restoreCost)) },
            "max" to f.max, "left" to s.usesLeft(f), "canUse" to s.canUse(f),
            "hitDie" to f.hitDie, "shortRestRegain" to f.shortRestRegain, "economy" to featureEconomy(f.text)?.name, "restoreSlots" to restore.toTypedArray(),
            "rolls" to rolls.arr { r ->
                val max = always && r.heal
                val e = s.rollExpr(r).let { if (max) it.maximised() else it }
                obj("label" to r.label, "heal" to (r.heal && !r.temp), "temp" to r.temp, "title" to "${f.baseName}: ${r.label}${if (r.type.isNotEmpty()) " (${r.type})" else ""}", "dice" to e.web(),
                    "atZero" to (if (r.heal && !max && s.maxHealAtZero && f.pool != null) e.maximised().web() else null))
            },
            "saves" to (listOfNotNull(f.save?.let { "${ABILITY_NAME[it.ability]} save, DC ${s.featureDc(it)}." }) +
                rolls.mapNotNull { it.save }.distinct().filter { it != f.save?.ability }.map { "${ABILITY_NAME[it]} save, DC $rollDc." }).arr(),
            "drawback" to f.drawback?.let { obj("trigger" to it.trigger) },
            "hasControls" to f.hasControls,
            "options" to s.poolOptions(f).map { s.features.indexOf(it) }.toTypedArray(),
        )
    }

    /** Uses it once, or spends [n] points of it. */
    fun use(i: Int, n: Int = 1): dynamic = c.useFeature(s, s.features[i], n).js()
    fun restoreWithPool(i: Int): dynamic = c.restoreWithPool(s, s.features[i]).js()
    fun undoUse(i: Int): dynamic = c.spendUse(s.features[i], -1).js()
    fun restoreUse(i: Int, slot: Int): dynamic = c.restoreUse(s, s.features[i], slot).js()

    /** Use a Channel Divinity option in battle: also the action or Bonus Action it takes. A Reaction is left to the player. */
    fun useInBattle(i: Int): dynamic = c.usePoolOption(s, s.features[i]).js()

    /** Font of Magic: what each slot level costs to make, and what it has now. */
    val slotCosts: Array<Any?> = s.slotCosts.entries.arr { (l, n) -> obj("level" to l, "cost" to n) }
    fun slotToPoints(i: Int, level: Int): dynamic = c.slotToPoints(s, s.features[i], level).js()
    fun pointsToSlot(i: Int, level: Int): dynamic = c.pointsToSlot(s, s.features[i], level).js()

    /** What is picked from a list and can be changed: invocations, maneuvers, Weapon Mastery. */
    val picks: Array<Any?> = s.pickGroups.arr { g ->
        obj("type" to g.type, "label" to g.label, "count" to g.count, "open" to g.open, "picked" to g.picked.arr(), "note" to g.changeNote, "options" to g.options.arr { pickJs(it) })
    }
    fun setPicks(type: String, names: Array<String>): dynamic = c.setPicks(type, names.toList()).js()

    val openChoices: Array<Any?> = s.openChoices.arr { f ->
        obj("name" to (f.optionOf ?: f.name), "text" to f.text, "roll" to f.optionRoll, "options" to f.options!!.arr { obj("name" to it.name, "text" to (it.text ?: "")) })
    }
    fun setOption(feature: String, option: String): dynamic = c.setOption(feature, option).js()
    val openSpellPicks: Array<Any?> = s.openSpellPicks.arr { p ->
        obj("source" to p.source, "level" to p.level, "count" to p.count, "options" to p.options.map { it.name }.arr())
    }
    fun pickSpell(i: Int, spell: String): dynamic = c.pickSpell(s.openSpellPicks[i], spell).js()
    val lineageChoice: dynamic = if (!s.needsLineage) null else s.race?.lineageTrait?.let { t ->
        obj("name" to t.name, "options" to t.lineage!!.arr { obj("id" to it.id, "name" to it.name) })
    }
    fun setLineage(id: String): dynamic = c.setLineage(id).js()

    val portentDice: Int = s.portentDice
    fun rollPortent(): dynamic = c.rollPortent(s.portentDice).js()
    fun setPortent(rolls: Array<Int>): dynamic = c.setPortent(rolls.toList()).js()
    fun usePortent(i: Int): dynamic = c.usePortent(i).js()

    val ward: dynamic = if (!s.hasWard) null else obj("created" to s.wardCreated, "hp" to s.wardHp, "max" to s.wardMax)
    fun createWard(): dynamic = c.wardCharge(s, 0).js()
    fun setWard(hp: Int): dynamic = c.setWard(s, hp).js()
    fun wardSlot(level: Int): dynamic = c.wardSpendSlot(s, level).js()

    /** Dark Gifts the DM can still give (and Origin feats with an invocation for it), with the skills and Expertise each asks for. */
    fun gifts(): Array<Any?> = s.gainableFeats.arr { g ->
        val skills = g.choice?.takeIf { it.type == "skills" }
        val options = (skills?.options(rules.skillNames) ?: emptyList()).filter { it !in c.skills }
        obj("name" to g.name, "gift" to (g.category == DARK_GIFT), "book" to g.bookTag, "text" to g.fullText, "skillOptions" to options.arr(), "skillCount" to minOf(skills?.count ?: 0, options.size), "expertise" to g.swapExpertise)
    }
    fun giftExpertise(skills: Array<String>): Array<String> = rules.skillNames.filter { (it in c.skills || it in skills) && s.skillRank(it) < 2 }.arr()
    fun gainGift(name: String, skills: Array<String>, expertise: String?): dynamic = c.gainFeat(rules.feat(name)!!, skills.toList(), expertise).js()

    // ---- Hit points ----

    val defences: Array<Any?> = s.defences.entries.arr { (t, d) -> obj("type" to t, "label" to d.label) }

    /** Every damage type with what the character has against it. */
    val damageTypes: Array<Any?> = DAMAGE_TYPES.arr { t ->
        val d = s.defence(t)
        val both = listOfNotNull("resist".takeIf { d.resist.isNotEmpty() }, "vulnerable".takeIf { d.vulnerable.isNotEmpty() })
        obj("type" to t, "label" to (if (d.normal) "" else d.label), "word" to (if (d.immune.isNotEmpty()) "immune" else both.joinToString(" + ")))
    }

    /** Goes through resist, immune, vulnerable and off. */
    fun nextDefence(type: String): dynamic =
        c.setDefence(type, when (c.defences[type]) { null -> "resist"; "resist" -> "immune"; "immune" -> "vulnerable"; else -> null }).js()

    /** [parts]: objects with amount and type. */
    fun damage(parts: dynamic, halved: Boolean, crit: Boolean): Damage = Damage(s.takeDamage(read<List<DamagePart>>(parts), halved, crit))
    fun heal(n: Int): dynamic = c.heal(n).js()
    fun gainTempHp(n: Int): dynamic = c.gainTempHp(n).js()
    fun clearTempHp(): dynamic = c.setTempHp(0).js()
    fun setHpBonus(n: Int): dynamic = c.setHpBonus(n).js()

    /** Killed without damage. `by`: the effect that stopped it. */
    fun kill(): dynamic = s.killOutright().let { (n, by) -> obj("character" to n.js(), "by" to by) }

    val dead: Boolean = c.dead
    val stable: Boolean = c.stable
    val dying: Boolean = c.dying
    val deathSave: dynamic = obj("bonus" to s.saveBonus("death"), "mod" to s.deathSaveMod.web(), "min" to s.deathSaveMin)
    fun enterDeathSave(d20: Int, bonus: Int): dynamic = s.deathSave(d20, bonus).let { (n, o) ->
        val good = o == DeathSaveOutcome.SUCCESS || o == DeathSaveOutcome.STABLE || o == DeathSaveOutcome.UP
        obj("character" to n.js(), "label" to o.label, "good" to good, "up" to (o == DeathSaveOutcome.UP))
    }
    fun stabilise(): dynamic = c.stabilise().js()
    fun clearDeathSaves(): dynamic = c.resetDeathSaves().js()

    // ---- Resting ----

    val canRest: Boolean = c.canRest
    val hitDiceLeft: Int = s.hitDiceLeft
    val inspirationOnLongRest: Boolean = s.inspirationOnLongRest
    fun setInspiration(on: Boolean): dynamic = c.setInspiration(on).js()
    fun shortRest(): dynamic = c.shortRest(s).js()
    fun longRest(): dynamic = c.longRest(s).js()
    fun hitDieHealing(roll: Int): Int = s.hitDieHealing(roll)
    fun spendHitDie(roll: Int): dynamic = s.spendHitDie(roll).js()
    fun undoHitDie(): dynamic = c.undoHitDie().js()
    fun restPrompts(rest: String): Array<Any?> = s.restPrompts(rest).arr { (name, p) ->
        more(p.js(), "name" to name, "tempHp" to (if (p.tempHp.isEmpty()) 0 else s.restTempHp(p)),
            "expertise" to (if (p.action == "expertise") s.swapExpertiseOptions(name).arr() else null),
            "use" to (if (p.action == "use") s.promptFeature(name)?.let { s.features.indexOf(it) } else null),
            "options" to (if (p.action == "option") s.promptOptions(name)?.let { f ->
                val key = f.optionOf ?: f.name
                obj("key" to key, "now" to c.featureOptions[key], "roll" to f.optionRoll, "list" to f.options!!.arr { it.name })
            } else null))
    }
    fun setExpertise(feat: String, skill: String): dynamic = c.setExpertise(feat, skill).js()
    fun newCantrips(): Array<String> = s.newCantrips.map { it.name }.arr()
    fun swapCantrip(old: String, new: String): dynamic = c.swapCantrip(old, new).js()
    fun chargeRolls(rest: String): Array<Any?> = c.chargeRolls(rules, rest).arr { (i, dice) -> obj("id" to i.id, "name" to i.name, "dice" to dice) }
    fun restSaves(rest: String): Array<Any?> = s.restSaves(rest).arr { obj("name" to it.name, "text" to it.text, "save" to it.restSave!!.save) }

    val preparePrompt: String? = s.preparePrompt
    val prepareNote: String? = s.prepareNote
    val prepareOne: Boolean = s.cls.prepareWhen == "one"
    val recoveryName: String = s.recoveryName
    val recoveryBudget: Int = s.recoveryBudget
    val recoveryUsed: Boolean = s.arcaneRecoveryUsed
    val anySpent: Boolean = s.anySpent
    fun recoverySum(slots: Array<Int>): Int = recoveryTotal(slots.toList())
    fun canRecoverSlot(slots: Array<Int>, j: Int): Boolean = canRecover(slots.toList(), j, s.spent, s.recoveryBudget)
    fun recover(slots: Array<Int>): dynamic = c.recover(s, slots.toList()).js()

    // ---- Spells ----

    val casts: Boolean = s.casts
    val hasSpellbook: Boolean = s.cls.spellbook
    val saveDc: Int = s.saveDc
    val spellAttack: Int = s.spellAttack
    val attackMod: dynamic = s.d20("spellAttack").copy(flat = 0).web()
    val slots: Array<Any?> = s.slots.withIndex().toList().arr { (j, n) -> obj("level" to j + 1, "max" to n, "left" to s.left(j), "spent" to s.spent[j]) }
    fun adjustSlot(level: Int, delta: Int): dynamic = c.adjustSlot(s, level - 1, delta).js()
    private fun spellRow(sp: Spell): dynamic = obj("spell" to book.spell(sp), "range" to s.rangeText(sp), "free" to s.freeCasts[sp.name]?.label)
    val known: Array<Any?> = s.known.arr { spellRow(it) }
    val ritualOnly: Array<Any?> = s.ritualOnly.sortedWith(BY_LEVEL_NAME).arr { spellRow(it) }
    val preparedLimit: Int = s.preparedLimit
    val alwaysPrepared: Array<String> = s.alwaysPrepared.arr()
    fun preparable(): Array<Any?> = s.preparable.arr { book.spell(it) }
    fun setPrepared(list: Array<String>): dynamic = c.copy(prepared = list.toList()).js()
    fun learnable(): Array<Any?> = s.learnable.arr {
        val cost = s.copyCost(it)
        obj("spell" to book.spell(it), "hours" to cost.hours, "gp" to cost.gp)
    }

    /** [gp]: what it costs, or null to add it without paying. */
    fun learn(spell: String, gp: Double?): dynamic = ((if (gp == null) null else c.learnAndPay(spell, gp)) ?: c.learn(spell)).js()
    fun endConcentration(): dynamic = c.endConcentration(rules).js()
    fun interventionSpells(): Array<Any?> = s.interventionSpells.arr { book.spell(it) }
    val spellRecall: Boolean = s.spellRecall

    /** Everything the cast dialog shows. [o]: level, atZero, targets, picked (material number to item id), intervention, components. */
    fun casting(name: String, o: dynamic): dynamic {
        val sp = s.spell(name)!!
        val intervention = o.intervention == true
        val levels = s.castLevels(sp)
        val level: Int = (o.level as? Int) ?: if (intervention) sp.level else s.defaultCastLevel(sp)
        val roll = sp.roll()
        val effect = rules.effectOfSpell(sp.name)
        val check = check(sp, o)
        val targets: Int = (o.targets as? Int) ?: 1
        val damage = if (roll == null) null else s.spellDamage(sp, if (sp.level == 0) 0 else level, targetAtZero = o.atZero == true, free = intervention)
        return obj(
            "spell" to book.spell(sp), "range" to s.rangeText(sp), "level" to level, "levels" to levels.arr { obj("level" to it, "left" to s.left(it - 1)) },
            "ritualOnly" to (!intervention && sp in s.ritualOnly),
            "untrained" to s.untrainedArmour.joinToString { it.name },
            "attack" to (roll?.attack == true), "save" to roll?.save?.let { ABILITY_NAME[it] }, "healing" to (roll?.healing == true), "damage" to damage?.web(),
            "damageType" to (roll?.damageType ?: ""), "maxHealAtZero" to (roll?.healing == true && s.maxHealAtZero),
            "endsConcentration" to (if (sp.concentration && c.concentration != sp.name) c.concentration else null),
            "effect" to effect?.let { obj("name" to it.name, "self" to it.self) },
            "free" to (if (intervention) null else s.freeCasts[sp.name]?.let { obj("label" to it.label, "left" to s.canCastFree(sp), "noComponents" to s.freeWithoutConcentration(sp)) }),
            "components" to check?.let { components(it, targets) },
        )
    }
    private fun check(sp: Spell, o: dynamic): ComponentCheck? {
        if (o.components != true || o.intervention == true || !sp.needsMaterial) return null
        val picked: Map<String, String> = if (o.picked == null) emptyMap() else read(o.picked)
        return s.checkComponents(sp, (o.targets as? Int) ?: 1, picked.mapKeys { it.key.toInt() })
    }
    private fun components(k: ComponentCheck, targets: Int): dynamic = obj(
        "ok" to k.ok, "noFocus" to k.noFocus, "focus" to k.focus, "perTarget" to k.priced.any { it.material.perTarget },
        "pouchGp" to pouchGp(), "canBuyPouch" to (pay(c.currency, cp(pouchGp())) != null),
        "priced" to k.priced.arr { (m, use) ->
            val others = if (m.sum) emptyList() else c.inventory.filter { i -> (rules.worth(i) ?: Double.MAX_VALUE) >= m.gp && !i.equipped }
            obj(
                "label" to m.label, "consumed" to m.consumed, "perTarget" to m.perTarget, "gp" to m.totalGp(targets),
                "canBuy" to (pay(c.currency, cp(m.totalGp(targets))) != null),
                "uses" to use?.entries?.joinToString { (id, n) -> (if (n > 1) "$n × " else "") + (c.inventory.find { it.id == id }?.name ?: "?") },
                "others" to others.arr { obj("id" to it.id, "name" to it.name) },
            )
        },
    )
    private fun cp(gp: Double) = kotlin.math.round(gp * 100).toInt()
    private fun pouchGp() = rules.item("Component Pouch")?.costGp ?: 25.0
    private fun withItem(i: Item, buyFor: Double?): dynamic {
        val purse = if (buyFor == null) c.currency else pay(c.currency, cp(buyFor)) ?: return null
        return c.copy(inventory = c.inventory + i, currency = purse).js()
    }

    /** A Component Pouch, bought or already there. */
    fun addPouch(id: String, buy: Boolean): dynamic =
        withItem(Item(id, "Component Pouch", weight = rules.item("Component Pouch")?.weight ?: 2.0), if (buy) pouchGp() else null)

    /** Material number [i] of [spell], bought or already there. */
    fun addMaterial(spell: String, i: Int, targets: Int, id: String, buy: Boolean): dynamic {
        val m = s.spell(spell)!!.pricedMaterials[i]
        return withItem(m.asItem(id, targets), if (buy) m.totalGp(targets) else null)
    }

    /**
     * Casts a spell. [o], on top of what [casting] gets: ritual, free, self (put its effect on me), economy (the part of the
     * turn it takes) and recall (the d4 of Boon of Spell Recall).
     */
    fun cast(name: String, o: dynamic): dynamic {
        val sp = s.spell(name)!!
        val free = o.free == true
        val ritual = o.ritual == true
        val intervention = o.intervention == true
        val level: Int = if (free || intervention || ritual && sp in s.ritualOnly) sp.level else (o.level as? Int) ?: s.defaultCastLevel(sp)
        val alone = free && s.freeWithoutConcentration(sp) // cast by a feature that needs no components or concentration
        val check = if (alone) null else check(sp, o)
        val start = if (check != null) c.useMaterials(check) else c
        val source = if (intervention) s.features.find { it.action == "divineIntervention" } else null
        val done = when {
            source != null -> start.spendUse(source)
            free -> start.castFree(s, sp)
            else -> start.cast(s, sp, level, ritual, o.recall as? Int)
        }
        val after = done.afterCast(rules, sp, o.self == true, level, concentrate = !alone)
        return (economy(o.economy as? String)?.let { after.use(it) } ?: after).js()
    }

    // ---- Battle ----

    val incapacitated: Boolean = s.incapacitated
    val incapacitatedBy: String = s.effects.filter { (it.incapacitated || "incapacitated" in it.implies) && it.id != "incapacitated" }.joinToString { it.name }
    val turn: dynamic = more(c.turn.js(), "max" to s.movementMax, "left" to s.movementLeft, "dashSpeed" to s.dashSpeed, "actionsMax" to s.actionsMax,
        "canAction" to s.canAction, "canBonus" to s.canBonus, "canReaction" to s.canReaction, "noReactions" to s.noReactions,
        "actionLabels" to s.actionLabels.arr(), "extraAction" to s.effects.any { it.extraAction }, "actionOrBonus" to s.effects.any { it.actionOrBonus },
        "stoppedBy" to s.effects.filter { it.speedZero }.joinToString { it.name })
    fun move(feet: Int): dynamic = c.move(feet, s.movementMax).js()
    fun dash(): dynamic = c.dash().js()
    fun setAction(on: Boolean): dynamic = (if (on) c.useAction() else c.undoAction()).js()
    fun setBonus(on: Boolean): dynamic = c.useBonus(on).js()
    fun setReaction(on: Boolean): dynamic = c.useReaction(on).js()
    fun nextTurn(): dynamic = c.nextTurn(rules).js()

    /** What can be done with "ACTION", "BONUS" or "REACTION". */
    fun battleOptions(economy: String): Array<Any?> = s.battleOptions(economy(economy)!!).withIndex().toList().arr { (i, o) ->
        obj(
            "i" to i, "anytime" to o.anytime, "name" to o.name, "book" to (o.spell?.bookTag ?: o.weapon?.bookTag ?: o.feature?.book), "detail" to o.detail, "spell" to o.spell?.name, "effect" to o.effect, "special" to o.special,
            "feature" to o.feature?.let { f -> s.features.indexOf(f).let { n -> if (n >= 0) features[n] else feature(n, f) } },
            "weapon" to o.weapon?.let { w ->
                obj("name" to w.name, "attack" to s.weaponAttack(w), "mod" to s.d20("weaponAttack").web(),
                    "mastery" to s.masteryOf(w)?.let { obj("name" to it.name, "text" to it.text) },
                    "damage" to s.weaponDice(w).arr { (label, _) -> obj("label" to label) })
            },
        )
    }

    /** Uses the option: its part of the turn, its effect and its limited use. */
    fun useOption(economy: String, i: Int): dynamic = c.useOption(s, s.battleOptions(economy(economy)!!)[i]).js()

    /** Extra damage that can be added to a weapon hit. [on]: counted unless the player switches it off. */
    val hitRolls: Array<Any?> = s.hitRolls.arr { (_, r) ->
        obj("label" to r.label, "dice" to s.rollExpr(r).toString(), "type" to r.type, "on" to (r.always || r.effect != null))
    }

    /** Damage of a hit with [weapon]: one of its damage options with the [hitRolls] that count. */
    fun hitDamage(weapon: String, option: Int, extra: Array<Int>): dynamic =
        s.hitDamage(s.weapons.first { it.name == weapon }, option, extra.map { s.hitRolls[it].second }).web()

    /** Durable: a Hit Die as a Bonus Action, without CON. */
    fun speedyRecovery(roll: Int): dynamic = s.spendHitDie(roll, addCon = false).useBonus().js()

    // ---- Effects ----

    /** The ones that count now, also those that come with another. */
    val effects: Array<Any?> = s.effects.arr { more(it.js(), "level" to (c.conditions[it.id] ?: 0), "bookTag" to it.bookTag) }

    /** id of an effect that only comes with another, to the names of those. */
    val implied: dynamic = obj(*s.impliedOnly.map { id -> id to s.effects.filter { id in it.implies }.joinToString { it.name } }.toTypedArray())
    val exhaustion: Int = s.exhaustion
    val concentration: dynamic = obj("bonus" to s.saveBonus("con"), "mod" to s.concentrationMod.web())

    /** Effects that aren't conditions or spells: Dodge, and the drawbacks this character has. */
    fun otherEffects(): Array<Any?> = s.otherEffects.arr { more(it.js(), "bookTag" to it.bookTag) }
    fun setEffect(id: String, on: Boolean): dynamic = (if (on) rules.effect(id)?.let { c.addEffect(it) } ?: c else c.endEffect(rules, id)).js()
    fun setEffectLevel(id: String, n: Int): dynamic = c.setEffectLevel(rules.effect(id)!!, n).js()
    fun endSpellEffects(): dynamic = c.endSpellEffects(rules).js()

    /** Effects to save against again on "damage" or at the "turnEnd". */
    fun repeatSaves(on: String): Array<Any?> = s.repeatSaves(on).arr { obj("id" to it.id, "name" to it.name, "save" to it.repeatSave!!.save) }

    // ---- Drawbacks ----

    val drawbackDc: Int = s.drawbackDc

    /** What can follow [roll]: a feature that rerolls it and the drawbacks to save against. */
    fun after(roll: dynamic): dynamic {
        val r = read<RollResult>(roll)
        return obj("reroll" to s.initiativeReroll(r)?.name, "drawbacks" to s.drawbacksAfter(r).map { s.features.indexOf(it) }.toTypedArray())
    }
    fun drawbackSave(i: Int): String = s.features[i].drawback!!.save

    /** The save against the drawback failed: the character and what happened. */
    fun failDrawback(i: Int): dynamic {
        val f = s.features[i]
        val spell = s.drawbackSpell(f)
        val time = f.drawback!!.duration
        return obj("character" to s.failDrawback(f).js(), "text" to when {
            spell != null -> "failed, you cast ${spell.name} without a slot."
            time != null -> "failed for ${Dice.roll("", Dice.parse(time.substringBefore(' '))).total} ${time.substringAfter(' ')} (${time.substringBefore(' ')}). The effect is on your sheet."
            else -> "failed, the effect is on your sheet."
        })
    }

    // ---- Items ----

    private fun oneDecimal(d: Double): String = d.asDynamic().toFixed(1) as String
    val carrying: String = oneDecimal(c.totalWeightLb())
    val capacity: Int = carryCapacityLb(s.ability("str"))
    val coinWeight: String = oneDecimal(coinWeightLb(c.currency))
    val items: Array<Any?> = c.inventory.arr { i ->
        val ref = rules.item(i)
        val ch = rules.chargesOf(i)
        more(i.js(),
            "book" to ref?.bookTag, "info" to listOfNotNull(ref?.category, ref?.damage, ref?.ac?.let { "AC $it" }, ref?.properties?.takeIf { it.isNotBlank() },
                if (i.weight > 0) "${fmtNum(i.weight)} lb each" else null, i.value?.let { "worth ${fmtNum(it)} gp" }).joinToString(" · "),
            "text" to (ref?.text ?: ""), "rarity" to ref?.rarity, "attunement" to (ref?.attunement == true), "gives" to (ref?.effectLines() ?: emptyList()).arr(),
            "proficient" to (ref == null || s.proficientWith(ref)), "armorType" to ref?.armorType, "weaponType" to ref?.weaponType,
            "uses" to ch?.let { obj("max" to it.max, "left" to rules.chargesLeft(i), "reset" to it.reset, "regain" to it.regain, "text" to it.resetText) },
            "worth" to rules.worth(i), "isFocus" to rules.isFocus(i))
    }
    val attunedCount: Int = s.attunedCount
    val maxAttuned: Int = s.maxAttuned
    fun equip(id: String, on: Boolean): dynamic = c.equip(s, id, on).js()
    fun attune(id: String, on: Boolean): dynamic = c.attune(id, on, s.maxAttuned)?.js()
    fun setQuantity(id: String, n: Int): dynamic = c.patchItem(id) { it.copy(qty = maxOf(1, n)) }.js()
    fun removeItem(id: String): dynamic = c.removeItem(id).js()

    /** [purse]: what is left after paying, or null. */
    fun addItem(id: String, name: String, qty: Int, weight: Double, purse: dynamic): dynamic {
        val n = c.addItem(id, name, qty, weight)
        return (if (purse == null) n else n.copy(currency = read(purse))).js()
    }
    fun setPurse(purse: dynamic): dynamic = c.copy(currency = read(purse)).js()

    /** Spend charges, or give them back with a negative number. */
    fun spendCharges(id: String, n: Int): dynamic = c.spendCharges(rules, id, n).js()

    /** Charges, worth and focus as the player set them; what is the same as the rules keeps following those. */
    fun changeItem(id: String, max: Int, reset: String, regain: String, worth: Double?, focus: Boolean): dynamic = c.patchItem(id) { i ->
        val ref = rules.item(i)
        val typed = ItemCharges(max, reset, regain.trim().ifEmpty { null }.takeIf { reset != RESET_NONE })
        val own = ref?.chargesInfo()
        i.copy(charges = if (max == 0 && own == null || typed == own) null else typed, chargesUsed = i.chargesUsed.coerceIn(0, max),
            value = worth?.takeIf { it != ref?.costGp }, focus = focus && !rules.isFocus(i.copy(focus = false)))
    }.js()

    fun rename(name: String): dynamic = c.copy(name = name.trim()).js()
}

/** What a hit does. [character] already has it applied, except for the concentration save. */
@JsExport
class Damage internal constructor(private val r: DamageResult) {
    val character: dynamic = r.character.js()
    val parts: Array<Any?> = r.parts.arr { (p, after) -> obj("amount" to p.amount, "type" to p.type, "after" to after) }
    val total: Int = r.total
    val ward: Int = r.ward
    val temp: Int = r.temp
    val concentrationDc: Int? = r.concentrationDc
    val concentrationLost: Boolean = r.concentrationLost
    val dropped: Boolean = r.dropped
    val dead: Boolean = r.dead
    val deathSaveFailed: Boolean = r.deathSaveFailed
    val savedBy: String? = r.savedBy
    val savers: Array<String> = r.savers.map { it.baseName }.arr()
    val repeatSaves: Array<Any?> = r.repeatSaves.arr { obj("id" to it.id, "name" to it.name, "save" to it.repeatSave!!.save) }
    val needsAttention: Boolean = r.concentrationDc != null || dropped || deathSaveFailed || savedBy != null || repeatSaves.isNotEmpty()

    /** The same hit, but a feature (Relentless Endurance) keeps you up. */
    fun useSaver(i: Int): Damage = Damage(r.useSaver(r.savers[i]))
}
