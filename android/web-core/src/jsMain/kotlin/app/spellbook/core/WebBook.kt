package app.spellbook.core

/** Everything in the rules file, without homebrew. Made once; [open] gives the part that is in use. */
@JsExport
class Library(rulesJson: String) {
    private val official = Rules.parse(rulesJson)

    /** [books]: ids of the source books that are on. [homebrew]: what the player made. */
    fun open(books: Array<String>, homebrew: dynamic): RuleBook = RuleBook(official, books.toSet(), read<List<Homebrew>>(homebrew).filter { !it.broken })
}

/** The rules from the books that are on, with the homebrew in them. */
@JsExport
class RuleBook internal constructor(private val official: Rules, private val on: Set<String>, private val mine: List<Homebrew>) {
    internal val rules = official.onlyBooks(on).withHomebrew(mine)
    private val everything = official.withHomebrew(mine)
    private val spellCache = HashMap<String, Any?>()

    internal fun spell(s: Spell): Any? = spellCache.getOrPut(s.name) { more(s.js(), "bookTag" to s.bookTag) }

    val books: Array<Any?> = everything.books.arr { more(it.js(), "count" to (everything.bookCounts[it.name] ?: 0), "on" to (it.name in on)) }
    val attributions: Array<String> = official.packs.mapNotNull { it.attribution }.arr()
    val skillNames: Array<String> = rules.skillNames.arr()
    val effects: Array<Any?> = rules.effects.arr { more(it.js(), "bookTag" to it.bookTag, "endsIntoName" to it.endsInto?.let { id -> rules.effect(id)?.name ?: id }) }
    val canCreate: Boolean = rules.classes.isNotEmpty() && rules.races.isNotEmpty() && rules.backgrounds.isNotEmpty()
    fun spells(): Array<Any?> = rules.spells.arr { spell(it) }

    // ---- Characters ----

    /** Fills in what an older character doesn't have. */
    fun fix(char: dynamic): dynamic = character(char).js()

    /** The class of this character is in the app and its book is on. */
    fun canOpen(char: dynamic): Boolean = rules.classes[char["class"] as? String] != null
    fun caption(char: dynamic): String {
        val c = character(char)
        val cls = rules.classOf(c)
        val sub = c.subclass?.let { cls?.subclasses?.get(it)?.name ?: it }
        return "${c.race} ${cls?.name ?: c.cls} ${c.level}" + (sub?.let { " ($it)" } ?: "") + (c.background?.let { " · $it" } ?: "")
    }

    /** Text about what this character uses from books that are off, or null. */
    fun missing(char: dynamic): String? {
        val m = everything.missing(character(char), on)
        if (m.isEmpty()) return null
        return "From books that are off: ${m.keys.take(4).joinToString()}${if (m.size > 4) " and ${m.size - 4} more" else ""} " +
            "(${m.values.map { it.first() }.distinct().joinToString()}). Some numbers can be wrong. Turn the books on in Settings if you own them."
    }
    fun sheet(char: dynamic): Sheet = Sheet(this, SheetInfo(rules, character(char)))
    fun levelUp(char: dynamic, draft: dynamic): LevelUp = LevelUp(this, LevelUpInfo(rules, character(char), read(draft)))

    // ---- Making a character ----

    val classes: Array<Any?> = rules.classes.entries.arr { (id, c) -> obj("id" to id, "name" to c.name, "book" to c.bookTag) }
    /** Books with species in them: name, label and the names of the species. */
    val speciesBooks: Array<Any?> = rules.speciesBooks.arr { b -> obj("name" to b.name, "title" to b.title, "species" to b.species.map { it.name }.arr()) }
    val backgrounds: Array<Any?> = rules.backgrounds.arr { b ->
        obj("name" to b.name, "book" to b.bookTag, "abilities" to b.abilities.arr(), "skills" to b.skills.arr(), "feat" to b.feat, "featFrom" to b.featFrom,
            "feats" to rules.backgroundFeats(b).arr { obj("name" to it.name, "book" to it.bookTag, "text" to it.fullText, "gift" to (it.category == DARK_GIFT)) })
    }
    /** "ARRAY", "ROLL" or "MANUAL". */
    fun pool(method: String): Array<Int> = initialPool(AbilityMethod.entries.first { it.name == method }).toTypedArray()
    /** Which place in the pool each ability gets: in the order of the class, or the default one. */
    fun assignment(cls: String?): dynamic = (if (cls == null) DEFAULT_ASSIGNMENT else arrayAssignment(rules.classes.getValue(cls))).js()
    fun assign(pool: Array<Int>, assignment: dynamic, ability: String, value: Int): dynamic =
        assignAbility(pool.toList(), read<Map<String, Int>>(assignment), ability, value).js()
    fun startOptionsOf(cls: String, background: String): dynamic = obj(
        "cls" to options(rules.classes[cls]?.equipment), "background" to options(rules.background(background)?.equipment),
    )
    private fun options(text: String?) = rules.startOptions(text).arr { more(it.js(), "summary" to it.summary) }

    /**
     * Checks the choices of the creator and makes the level 0 character that level-up starts with. [o]: name, race, cls,
     * background, feat, pool, assignment, threeWay, plus2, plus1, gear (option number of class and background, -1 for
     * nothing) and gearItems (two lists of picked items by item number).
     */
    fun create(o: dynamic, newId: () -> String): dynamic {
        val bg = rules.background(o.background as? String)
        val pool = (o.pool as Array<Int>).toList()
        val assignment = read<Map<String, Int>>(o.assignment)
        val feat = (o.feat as? String)?.takeIf { f -> bg != null && rules.backgroundFeats(bg).any { it.name == f } }
        val three = o.threeWay == true
        val plus2 = o.plus2 as String
        val plus1 = o.plus1 as String
        val scores = if (bg == null) null else finalAbilities(pool, assignment, backgroundBonus(bg, three, plus2, plus1))
        val texts = listOf(rules.classes[o.cls as String]?.equipment, bg?.equipment)
        val none = StartOption("", emptyList(), 0)
        val gear = texts.mapIndexed { j, t -> rules.startOptions(t).getOrNull((o.gear as Array<Int>)[j]) ?: none }
        val picks = (o.gearItems as Array<dynamic>).flatMapIndexed { j, m -> read<Map<String, String>>(m).map { (i, n) -> (j to i.toInt()) to n } }.toMap()
        val gearDone = startPicksDone(gear, picks)
        val ok = bg != null && feat != null && rules.race(o.race as? String) != null && canCreate(o.name as String, pool, assignment, three, plus2, plus1)
        return obj(
            "abilities" to scores?.js(), "gearDone" to gearDone, "ok" to (ok && gearDone),
            "make" to { newCharacter(newId(), o.name as String, o.race as String, o.cls as String, bg!!, scores!!, feat!!).withStartingEquipment(rules, gear, picks, newId).js() },
        )
    }

    // ---- Items to add ----

    /** Premade items with [text] in the name. */
    fun findItems(text: String): Array<Any?> = rules.items.filter { it.name.contains(text.trim(), ignoreCase = true) }.take(8).arr { shopItem(it) }
    fun itemCalled(name: String): dynamic = rules.items.find { it.name.equals(name.trim(), ignoreCase = true) }?.let { shopItem(it) }
    private fun shopItem(e: Equipment): dynamic = obj("name" to e.name, "book" to e.bookTag, "weight" to e.weight, "text" to e.text, "cp" to e.costGp?.let { kotlin.math.round(it * 100).toInt() },
        "info" to listOfNotNull(e.category, e.cost.ifBlank { null }, e.damage, e.ac?.let { "AC $it" }, e.properties?.takeIf { it.isNotBlank() }, "${fmtNum(e.weight)} lb",
            if (e.attunement) "attunement" else null).joinToString(" · "))

    // ---- Homebrew ----

    private fun hb(v: dynamic): Homebrew = read(v)
    private fun kind(id: String) = HomebrewKind.entries.first { it.name == id }
    private fun hbJs(h: Homebrew): dynamic = h.js()

    fun kindOf(h: dynamic): String = hb(h).kind.name
    fun nameOf(h: dynamic): String = hb(h).name
    fun blank(kind: String, id: String): dynamic = hbJs(Homebrew.blank(kind(kind), id))
    fun renamed(h: dynamic, name: String): dynamic = hbJs(hb(h).withName(name))
    /** A copy to change, with a name that is free. */
    fun copyOf(h: dynamic, id: String): dynamic {
        val c = hb(h).copy(id = id)
        val name = generateSequence(2) { it + 1 }.map { "${c.name.take(50)} ($it)" }.first { !nameTaken(c, it, official, mine) }
        return hbJs(c.withName(name))
    }
    /** What everything the player made is called, for the list. */
    fun homebrewList(): Array<Any?> = mine.sortedBy { it.name.lowercase() }.arr { h ->
        obj("record" to hbJs(h), "id" to h.id, "name" to h.name, "kind" to h.kind.name, "caption" to h.caption(rules))
    }

    /** Names of what has to be told before deleting: characters that have it, and other homebrew that needs it. */
    fun usesOf(h: dynamic, chars: dynamic): dynamic {
        val x = hb(h)
        return obj("characters" to (chars as Array<dynamic>).map { character(it) }.filter(x::usedBy).map { it.name }.arr(),
            "homebrew" to mine.filter { o -> o.id != x.id && withNeeded(o, mine).any { it.id == x.id } }.map { it.name }.arr())
    }

    /**
     * Saves [records] into the homebrew. When one got another name, the rest of the homebrew and [chars] follow.
     * Returns the whole list and the characters that changed.
     */
    fun keep(records: dynamic, chars: dynamic): dynamic {
        var all = mine
        val before = (chars as Array<dynamic>).map { character(it) }
        var people = before
        for (h in read<List<Homebrew>>(records).map { it.withName(it.name.trim()) }) {
            val old = all.find { it.id == h.id }
            all = all.filter { it.id != h.id } + h
            if (old != null && old.name != h.name) {
                all = all.map { if (it.id == h.id) it else it.renamedUse(h.kind, old.name, h.name) }
                people = people.map { it.renamedUse(h.kind, old.name, h.name) }
            }
        }
        return obj("homebrew" to all.js(), "characters" to people.filter { it !in before }.arr { it.js() })
    }

    /** The builder: what is missing on each page, and the last page. */
    fun checkDraft(h: dynamic): dynamic {
        val x = hb(h)
        val list = mine.filter { it.id != x.id } + x
        return obj(
            "problems" to obj(*x.kind.steps.map { it.name to x.problem(it, official, list) }.toTypedArray()),
            "warnings" to x.warnings(official, list).arr(),
            "lines" to x.summaryLines(rules).arr { (t, v) -> obj("title" to t, "text" to v) },
            "features" to x.allFeatures.arr { (l, f) -> obj("level" to l, "name" to f.name, "text" to listOf(f.shortText(), f.text ?: "").distinct().filter { it.isNotBlank() }.joinToString("\n")) },
        )
    }

    // Spells
    fun spellParts(spell: dynamic): dynamic = read<Spell>(spell).parts.js()
    fun withSpellParts(spell: dynamic, parts: dynamic): dynamic = read<Spell>(spell).withParts(read(parts)).js()
    fun blankEffect(): dynamic = Effect("", "").js()
    fun blankDice(): dynamic = SpellDice().js()
    /** Classes with a real spell list, also when the class itself isn't in the app. */
    fun spellListNames(): Array<String> = rules.spells.flatMap { it.classes }.groupingBy { it }.eachCount().filter { it.value >= 20 }.keys.sorted().arr()

    // Items
    fun itemType(item: dynamic): String = read<Equipment>(item).itemType
    fun withItemType(item: dynamic, type: String): dynamic = read<Equipment>(item).withType(type).js()
    fun weaponParts(item: dynamic): dynamic = read<Equipment>(item).weaponParts.js()
    fun withWeaponParts(item: dynamic, parts: dynamic): dynamic = read<Equipment>(item).withWeapon(read(parts)).js()

    // Changes to the sheet
    fun bonusLines(bonuses: dynamic): Array<Any?> = (if (bonuses == null) null else read<Bonuses>(bonuses)).toLines().arr { more(it.js(), "text" to it.text) }
    fun toBonuses(lines: dynamic): dynamic = read<List<BonusLine>>(lines).toBonuses()?.js()

    // Features
    fun blankFeature(name: String): dynamic = Feature(name).js()
    fun featureProblemOf(f: dynamic): String? = featureProblem(read(f))
    fun featureText(f: dynamic): String = read<Feature>(f).shortText()
    /** The features of a homebrew thing: objects with level and feature. */
    fun featuresOf(h: dynamic): Array<Any?> = hb(h).allFeatures.arr { (l, f) -> obj("level" to l, "feature" to f.js()) }
    fun withFeatureList(h: dynamic, list: dynamic): dynamic =
        hbJs(hb(h).withFeatures((list as Array<dynamic>).map { (it.level as Int) to read<Feature>(it.feature) }.sortedBy { it.first }))

    // Choices that can be "any" or a list
    fun originFeats(): Array<Any?> = rules.feats.filter { it.origin }.sortedBy { it.name }.arr { obj("name" to it.name, "book" to it.bookTag, "text" to it.text) }

    // Starting equipment
    fun equipmentOf(text: String?): dynamic {
        val options = rules.startOptions(text)
        val a = options.firstOrNull { it.items.isNotEmpty() || options.size > 1 }
        return obj("items" to (a?.items ?: emptyList()).arr { obj("name" to it.name, "qty" to it.qty) }, "gp" to (a?.gp ?: 0), "orGp" to (options.lastOrNull { it !== a }?.gp ?: 0))
    }
    fun equipmentTextOf(items: dynamic, gp: Int, orGp: Int): String? =
        equipmentText((items as Array<dynamic>).map { (it.name as String) to (it.qty as Int) }, gp, orGp)
    fun startingItems(): Array<String> = rules.startingItemNames().arr()

    // ---- Sharing ----

    /** What goes along with [h] and the code for it. [family]: also its subclasses and spells. */
    fun share(h: dynamic, family: Boolean): dynamic {
        val x = hb(h)
        val more = belongingTo(x, mine)
        val list = (withNeeded(x, mine) + if (family) more.flatMap { withNeeded(it, mine) } else emptyList()).distinctBy { it.id }
        return obj("family" to more.map { it.name }.arr(), "along" to list.filter { it.id != x.id }.map { it.name }.arr(), "code" to shareCode(list))
    }
    /** Reads a code. Throws an error with a message for the player. */
    fun readShared(text: String): Shared = Shared(compareIncoming(readShareCode(text), official, mine), official, mine)
}

/** Something a friend shared, compared with what is here. */
@JsExport
class Shared internal constructor(private val found: List<IncomingItem>, private val official: Rules, private val mine: List<Homebrew>) {
    val items: Array<Any?> = found.arr { i ->
        obj("id" to i.record.id, "name" to i.record.name, "kind" to i.record.kind.label, "state" to i.state.name, "problem" to i.problem,
            "old" to i.old?.name?.takeIf { it != i.record.name }, "choices" to i.choices.arr { obj("id" to it.name, "label" to it.label) })
    }
    val canAdd: Boolean = found.any { it.problem == null && it.state != Incoming.SAME }

    /** The records to save. [choices]: record id to the id of a choice. */
    fun resolve(choices: dynamic, newId: () -> String): dynamic =
        resolveIncoming(found, read<Map<String, String>>(choices).mapValues { (_, v) -> Resolve.entries.first { it.name == v } }, official, mine, newId).js()
}

internal fun pickJs(o: PickOption): dynamic = obj("name" to o.name, "text" to o.text, "book" to o.book)

/** One level up: the steps and what can be picked with the choices so far. */
@JsExport
class LevelUp internal constructor(private val book: RuleBook, private val i: LevelUpInfo) {
    private val c = i.char
    private fun spells(l: List<Spell>) = l.arr { book.spell(it) }
    private fun feat(f: Feat) = obj("name" to f.name, "book" to f.bookTag, "label" to f.label, "origin" to f.origin, "text" to f.pickText)

    val level: Int = i.lvl
    val steps: Array<String> = i.steps.map { it.name }.arr()
    fun canAdvance(step: String): Boolean = i.canAdvance(Step.entries.first { it.name == step })

    val hitDie: Int = i.cls.hitDie
    val conMod: Int = i.conMod
    val hpBonus: Int = i.hpBonus
    val hpGain: Int = i.hpGain
    val averageRoll: Int = i.averageRoll

    val lineage: dynamic = i.lineageTrait?.let { t ->
        obj("name" to t.name, "text" to t.text, "options" to t.lineage!!.arr { l ->
            obj("id" to l.id, "name" to l.name, "text" to listOf(l.text, l.spells.joinToString(" · ") { "${it.spell} (level ${it.level})" }).filter { it.isNotBlank() }.joinToString("\n"))
        })
    }
    fun raceFeats(): dynamic = obj("name" to i.raceFeatTrait?.name, "count" to i.raceFeatCount, "options" to i.raceFeatOptions.arr { feat(it) })

    /** Groups of skills to pick from: the key in the draft, a title, how many and the options. */
    fun skills(): Array<Any?> = listOf(
        listOf("classSkills", "Class skills", i.classSkillsNeeded, i.classSkillOptions),
        listOf("raceSkills", i.raceSkillTrait?.name, i.raceSkillsNeeded, i.raceSkillOptions),
        listOf("featSkills", i.skillSources.joinToString { it.first }, i.featSkillsNeeded, i.featSkillOptions),
    ).filter { (it[2] as Int) > 0 }.arr { (k, title, n, options) -> obj("key" to k, "title" to title, "count" to n, "options" to (options as List<*>).toTypedArray()) }

    fun expertise(): dynamic = obj("name" to i.choiceFeature?.name, "count" to i.expertiseNeeded, "options" to i.expertiseOptions.arr(),
        "feat" to i.expertiseFeat?.name, "featOptions" to i.featExpertiseOptions.arr())

    fun feats(): Array<Any?> = i.featOptions.arr { feat(it) }
    private fun score(k: String): dynamic = obj("key" to k, "label" to "${ABILITY_NAME[k]} (${c.ability(k)})")
    val asi: dynamic = if (i.feat?.asi != true) null else obj("options" to ABILITIES.filter { c.ability(it) < 20 }.arr { score(it) }, "allowed" to i.asiAllowed(i.d.asi))
    val increase: dynamic = i.feat?.abilityIncrease?.let {
        obj("amount" to it.amount, "max" to it.max, "options" to i.featAbilityOptions.arr { k -> score(k) }, "save" to (i.feat?.saveProficiency == true))
    }

    fun subclasses(): Array<Any?> = i.subclassOptions.entries.arr { (id, sc) ->
        obj("id" to id, "name" to sc.name, "book" to sc.bookTag, "text" to listOfNotNull(sc.note, sc.features[i.lvl]?.joinToString(", ") { it.name },
            sc.spells[i.lvl]?.let { "Always prepared: " + it.joinToString(", ") }).joinToString("\n"))
    }
    fun options(): Array<Any?> = i.optionFeatures.arr { f -> obj("name" to f.name, "text" to f.text, "options" to f.options!!.arr { obj("name" to it.name, "text" to (it.text ?: "")) }) }

    /** New picks from a list (invocations, Weapon Mastery): how many, what is picked now and what there is. */
    fun picks(): Array<Any?> = i.pickGroups.arr { g ->
        val had = c.picks[g.type] ?: emptyList()
        obj("type" to g.type, "label" to g.label, "count" to g.count - had.size, "had" to had.arr(), "picked" to (i.d.picks[g.type] ?: emptyList()).arr(), "options" to g.options.filter { it.name !in had }.arr { pickJs(it) })
    }

    val maxSlotLevel: Int = i.maxSlotLevel
    fun grant(): dynamic = obj("name" to i.grantFeature?.name, "school" to i.grant?.school, "count" to i.grantCount, "spells" to spells(i.grantOptions))
    fun newSpells(): dynamic = obj(
        "gainCantrips" to i.gainCantrips, "needCantrips" to i.needCantrips, "cantrips" to spells(i.cantripOptions),
        "gainSpells" to i.gainSpells, "needSpells" to i.needSpells, "spells" to spells(i.spellOptions),
    )
    fun spellChoices(): Array<Any?> = i.spellChoiceFeatures.arr { f ->
        val sc = f.spellChoice
        obj("name" to f.name, "text" to f.text, "key" to sc.key, "list" to sc.list, "picks" to sc.picks.arr { p ->
            obj("level" to p.level, "count" to i.spellChoiceNeed(sc, p), "picked" to i.spellChoicePicked(sc, p).arr(), "spells" to spells(i.spellChoiceOptions(sc, p)))
        })
    }

    fun summary(): Array<Any?> = i.summary().arr { (t, v) -> obj("title" to t, "text" to v) }
    fun apply(): dynamic = i.apply().js()
}
