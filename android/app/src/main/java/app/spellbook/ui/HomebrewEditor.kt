package app.spellbook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.spellbook.AppViewModel
import app.spellbook.core.ABILITIES
import app.spellbook.core.ABILITY_NAME
import app.spellbook.core.AbilityIncrease
import app.spellbook.core.CAST_FULL
import app.spellbook.core.CAST_HALF
import app.spellbook.core.CAST_NONE
import app.spellbook.core.Casting
import app.spellbook.core.Choice
import app.spellbook.core.ClassDef
import app.spellbook.core.DAMAGE_TYPES
import app.spellbook.core.Effect
import app.spellbook.core.FeatGrant
import app.spellbook.core.Feature
import app.spellbook.core.HbStep
import app.spellbook.core.Homebrew
import app.spellbook.core.HomebrewKind
import app.spellbook.core.ITEM_TYPES
import app.spellbook.core.ItemCharges
import app.spellbook.core.RESET_LONG
import app.spellbook.core.RESET_NONE
import app.spellbook.core.RESET_SHORT
import app.spellbook.core.Rules
import app.spellbook.core.Spell
import app.spellbook.core.SpellDice
import app.spellbook.core.TEST_TOKENS
import app.spellbook.core.WEAPON_PROPERTIES
import app.spellbook.core.allFeatures
import app.spellbook.core.equipmentText
import app.spellbook.core.fmtNum
import app.spellbook.core.itemType
import app.spellbook.core.parts
import app.spellbook.core.problem
import app.spellbook.core.startOptions
import app.spellbook.core.startingItemNames
import app.spellbook.core.steps
import app.spellbook.core.testName
import app.spellbook.core.warnings
import app.spellbook.core.weaponParts
import app.spellbook.core.withFeatures
import app.spellbook.core.withParts
import app.spellbook.core.withType
import app.spellbook.core.withWeapon
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Step by step: one subject per page, what is missing at the bottom, and everything together on the last page. */
@Composable
fun HomebrewEditor(vm: AppViewModel, rules: Rules) {
    val h = vm.draft ?: return
    val official = vm.officialRules ?: return
    val isNew = vm.homebrew.none { it.id == h.id }
    val mine = vm.homebrew.filter { it.id != h.id } + h
    val steps = h.kind.steps
    val i = vm.draftStep.coerceIn(steps.indices)
    val step = steps[i]
    var reached by remember(h.id) { mutableStateOf(if (isNew) i else steps.lastIndex) }
    var leave by remember { mutableStateOf(false) }
    fun go(j: Int) { vm.draftStep = j; reached = maxOf(reached, j) }
    fun set(n: Homebrew) { vm.draft = n }
    BackHandler { if (i > 0) go(i - 1) else leave = true }
    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }

    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(progress = { (i + 1f) / steps.size }, modifier = Modifier.fillMaxWidth())
        // Jump back to a page, or to any page when editing
        LazyRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(reached + 1) { j -> ChoiceButton(j == i, { go(j) }) { Text("${j + 1}. ${steps[j].title}", style = MaterialTheme.typography.labelMedium, maxLines = 1) } }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(step.title.uppercase(), style = MaterialTheme.typography.headlineSmall)
            key(h.id, step) {
                when (step) {
                    HbStep.BASICS -> Basics(h, rules, ::set)
                    HbStep.CASTING -> CastingStep(h.spell!!) { set(h.copy(spell = it)) }
                    HbStep.COMPONENTS -> ComponentsStep(h.spell!!) { set(h.copy(spell = it)) }
                    HbStep.EFFECT -> EffectStep(h.spell!!) { set(h.copy(spell = it)) }
                    HbStep.TARGET -> TargetStep(h.spell!!) { set(h.copy(spell = it)) }
                    HbStep.LISTS -> ListsStep(h.spell!!, rules) { set(h.copy(spell = it)) }
                    HbStep.DETAILS -> DetailsStep(h, ::set)
                    HbStep.BONUSES -> ItemBonusStep(h, rules, ::set)
                    HbStep.CHARGES -> ChargesStep(h, ::set)
                    HbStep.ABILITY -> FeatStep(h, ::set)
                    HbStep.FEAT -> FeatPick(h, rules, ::set)
                    HbStep.SKILLS -> if (h.cls != null) ClassTraining(h.cls!!, rules) { set(h.copy(cls = it)) } else BackgroundSkills(h, rules, ::set)
                    HbStep.EXTRAS -> SpeciesExtras(h, rules, ::set)
                    HbStep.SPELLCASTING -> ClassCasting(h.cls!!, rules) { set(h.copy(cls = it)) }
                    HbStep.SPELLS -> SubclassSpells(h, rules, ::set)
                    HbStep.FEATURES -> FeaturesStep(h, rules, ::set)
                    HbStep.EQUIPMENT -> EquipmentStep(h, rules, ::set)
                    HbStep.SUMMARY -> HomebrewSummary(h, rules, h.warnings(official, mine))
                }
            }
        }
        val problem = h.problem(step, official, mine)
        val left = if (step == HbStep.SUMMARY) steps.mapNotNull { st -> h.problem(st, official, mine)?.let { st to it } } else emptyList()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (problem != null) Text(problem, color = Warn, style = MaterialTheme.typography.bodySmall)
            for ((st, p) in left) TextButton({ go(steps.indexOf(st)) }) { Text("${st.title}: $p", color = Warn) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ if (i > 0) go(i - 1) else leave = true }) { Text(if (i > 0) "Back" else "Cancel") }
                if (step == HbStep.SUMMARY) Button({ vm.saveDraft() }, enabled = left.isEmpty()) { Text(if (isNew) "Save ${h.kind.label}" else "Save changes") }
                else Button({ go(i + 1) }, enabled = problem == null) { Text("Next") }
            }
        }
    }
    if (leave) AlertDialog(
        onDismissRequest = { leave = false },
        title = { Text("Stop without saving?") },
        text = { Text(if (isNew) "This ${h.kind.label} isn't saved yet." else "Your changes to ${h.name} won't be saved.") },
        dismissButton = { TextButton({ leave = false }) { Text("Keep going") } },
        confirmButton = { Button({ leave = false; vm.closeDraft() }) { Text("Stop") } },
    )
}

// ---- The basics ----

@Composable
private fun Basics(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    TextInput("Name of the ${h.kind.label}", h.name, { set(h.withName(it)) })
    h.spell?.let { s ->
        Stepper("Spell level", s.level, 0..9, { set(h.copy(spell = s.copy(level = it))) }, { if (it == 0) "Cantrip" else "$it" })
        SelectField("School", s.school, SCHOOLS, { it }, { set(h.copy(spell = s.copy(school = it))) }, Modifier.fillMaxWidth())
    }
    h.item?.let { i ->
        SelectField("Kind of item", i.itemType, ITEM_TYPES, { it }, { set(h.copy(item = i.withType(it))) }, Modifier.fillMaxWidth())
        SelectField("Rarity", i.rarity ?: "", listOf("") + RARITIES, { it.ifEmpty { "Not magical" }.replaceFirstChar(Char::uppercase) }, {
            set(h.copy(item = i.copy(rarity = it.ifEmpty { null }, attunement = i.attunement && it.isNotEmpty())))
        }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("Weight (lb)", i.weight, Modifier.weight(1f)) { set(h.copy(item = i.copy(weight = it))) }
            DecimalField("Worth (gp)", i.costGp ?: 0.0, Modifier.weight(1f)) { set(h.copy(item = i.copy(costGp = it.takeIf { v -> v > 0 }, cost = if (it > 0) "${fmtNum(it)} gp" else ""))) }
        }
    }
    h.feat?.let { f ->
        Segmented(listOf(true to "Origin feat (level 1)", false to "General feat"), f.origin) { set(h.copy(feat = f.copy(origin = it, minLevel = if (it) 1 else 4))) }
        if (!f.origin) Stepper("From level", f.minLevel, 1..20, { set(h.copy(feat = f.copy(minLevel = it))) })
        TextInput("Prerequisite (optional)", f.prerequisite ?: "", { set(h.copy(feat = f.copy(prerequisite = it.ifEmpty { null }))) }, hint = "Strength 13 or higher")
        MutedText("The app checks ability scores written like \"Strength 13\". Anything else is only shown.")
        SwitchRow("Can be taken more than once", null, f.repeatable) { set(h.copy(feat = f.copy(repeatable = it))) }
    }
    h.background?.let { b ->
        MutedText("Choose three abilities this background can raise: ${b.abilities.size}/3")
        ChipPick(ABILITY_OPTIONS, b.abilities) { k -> set(h.copy(background = b.copy(abilities = if (k in b.abilities || b.abilities.size < 3) ABILITIES.filter { it in b.abilities.flip(k) } else b.abilities))) }
    }
    h.species?.let { r ->
        SelectField("Size", r.size, listOf("Small", "Medium", "Small or Medium", "Large"), { it }, { set(h.copy(species = r.copy(size = it))) }, Modifier.fillMaxWidth())
        Stepper("Speed (feet)", r.speed / 5, 0..24, { set(h.copy(species = r.copy(speed = it * 5))) }, { "${it * 5}" })
    }
    h.cls?.let { c ->
        MutedText("Hit Die")
        Segmented(listOf(6, 8, 10, 12).map { it to "d$it" }, c.hitDie) { set(h.copy(cls = c.copy(hitDie = it))) }
        val main = c.abilityPriority.firstOrNull()
        SelectField("Most important ability", main, ABILITIES, { ABILITY_NAME.getValue(it) }, {
            set(h.copy(cls = c.copy(abilityPriority = (listOf(it, "con", "dex") + ABILITIES).distinct(), spellAbility = if (c.spellAbility == main || main == null) it else c.spellAbility)))
        }, Modifier.fillMaxWidth())
        MutedText("Saving throws it is proficient in: ${c.saveProficiencies.size}/2")
        ChipPick(ABILITY_OPTIONS, c.saveProficiencies) { k -> if (k in c.saveProficiencies || c.saveProficiencies.size < 2) set(h.copy(cls = c.copy(saveProficiencies = c.saveProficiencies.flip(k)))) }
    }
    h.subclass?.let { s ->
        SelectField("It belongs to", h.of, rules.classes.keys.toList(), { rules.classes[it]?.name ?: "A class that isn't in the app now" }, { set(h.copy(of = it)) }, Modifier.fillMaxWidth())
        TextInput("In one line (optional)", s.note ?: "", { set(h.copy(subclass = s.copy(note = it.ifEmpty { null }))) }, hint = "Shown when you choose it")
    }
}

private val SCHOOLS = listOf("Abjuration", "Conjuration", "Divination", "Enchantment", "Evocation", "Illusion", "Necromancy", "Transmutation")
private val RARITIES = listOf("common", "uncommon", "rare", "very rare", "legendary", "artifact")

@Composable
private fun DecimalField(label: String, value: Double, modifier: Modifier, onChange: (Double) -> Unit) {
    var text by remember { mutableStateOf(if (value == 0.0) "" else fmtNum(value)) }
    NumberField(label, text, { text = it.take(9); onChange(it.take(9).toDoubleOrNull() ?: 0.0) }, modifier, decimal = true)
}

// ---- Spells ----

/** A choice from [options], or something typed in. */
@Composable
private fun SelectOrType(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var own by remember { mutableStateOf(value !in options) }
    SelectField(label, if (own) OTHER else value, options + OTHER, { it }, { own = it == OTHER; onChange(if (own) "" else it) }, Modifier.fillMaxWidth())
    if (own) TextInput("$label, in your own words", value, onChange)
}
private const val OTHER = "Something else"

@Composable
private fun CastingStep(s: Spell, set: (Spell) -> Unit) {
    SelectOrType("Casting time", s.time, listOf("1 Action", "1 Bonus Action", "1 Reaction", "1 minute", "10 minutes", "1 hour", "8 hours")) { set(s.copy(time = it)) }
    if ("reaction" in s.time.lowercase()) MutedText("Write what you react to in the text of the spell.")
    SelectOrType("Range", s.range, listOf("Self", "Touch", "10 feet", "30 feet", "60 feet", "90 feet", "120 feet", "150 feet", "300 feet")) { set(s.copy(range = it)) }
    val lasts = s.duration.removePrefix("Concentration, up to ")
    fun duration(d: String, conc: Boolean) = s.copy(duration = if (conc) "Concentration, up to $d" else d, concentration = conc)
    SelectOrType("How long it lasts", lasts, listOf("Instantaneous", "1 round", "1 minute", "10 minutes", "1 hour", "8 hours", "24 hours", "Until dispelled")) {
        set(duration(it, s.concentration && it != "Instantaneous"))
    }
    if (lasts != "Instantaneous") SwitchRow("Concentration", "It ends when you lose concentration.", s.concentration) { set(duration(lasts, it)) }
    SwitchRow("Ritual", "Can be cast in 10 minutes more, without a slot.", s.ritual) { set(s.copy(ritual = it)) }
}

@Composable
private fun ComponentsStep(s: Spell, set: (Spell) -> Unit) {
    val p = s.parts
    SwitchRow("Verbal (V)", "You say something.", p.v) { set(s.withParts(p.copy(v = it))) }
    SwitchRow("Somatic (S)", "You need a free hand.", p.s) { set(s.withParts(p.copy(s = it))) }
    SwitchRow("Material (M)", "You need a thing, or a pouch or focus when it has no price.", p.m) { set(s.withParts(p.copy(m = it))) }
    if (!p.m) return
    TextInput("What is it?", p.material, { set(s.withParts(p.copy(material = it.replace("(", "").replace(")", "")))) }, hint = "a silver bell")
    DecimalField("Worth at least (gp), empty for no price", p.gp, Modifier.fillMaxWidth()) { set(s.withParts(p.copy(gp = it, consumed = p.consumed && it > 0))) }
    if (p.gp > 0) SwitchRow("Used up by the spell", "It disappears from the inventory when you cast.", p.consumed) { set(s.withParts(p.copy(consumed = it))) }
    MutedText("Shown as: ${s.components}")
}

@Composable
private fun EffectStep(s: Spell, set: (Spell) -> Unit) {
    TextInput("What the spell does", s.text, { set(s.copy(text = it)) }, lines = 5)
    if (s.level > 0) TextInput("With a higher slot (optional)", s.higher, { set(s.copy(higher = it)) }, lines = 2)
    Section("Dice")
    MutedText("So the app can roll it for you.")
    val d = s.dice ?: SpellDice()
    fun dice(n: SpellDice) = set(s.copy(dice = n.takeIf { it.attack || it.save != null || it.damage.isNotBlank() }))
    SelectField("How you hit", if (d.attack) "attack" else d.save ?: "", listOf("", "attack") + ABILITIES,
        { when (it) { "" -> "It just works"; "attack" -> "Spell attack roll"; else -> "${ABILITY_NAME[it]} saving throw" } },
        { dice(d.copy(attack = it == "attack", save = it.takeIf { k -> k in ABILITIES })) }, Modifier.fillMaxWidth())
    TextInput("Damage or healing dice (optional)", d.damage, { dice(d.copy(damage = it)) }, hint = "2d6")
    if (d.damage.isBlank()) return
    Segmented(listOf(false to "Damage", true to "Healing"), d.heal) { dice(d.copy(heal = it, type = "")) }
    if (!d.heal) SelectField("Damage type", d.type.ifEmpty { null }, DAMAGE_TYPES, { it }, { dice(d.copy(type = it)) }, Modifier.fillMaxWidth())
    SwitchRow("Add your spellcasting modifier", null, d.addMod) { dice(d.copy(addMod = it)) }
    if (s.level > 0) TextInput("Extra dice per higher slot level (optional)", d.perLevel, { dice(d.copy(perLevel = it)) }, hint = "1d6")
    else SwitchRow("Grows with your level", "Twice the dice at level 5, three times at 11, four times at 17.", d.grows) { dice(d.copy(grows = it)) }
}

@Composable
private fun TargetStep(s: Spell, set: (Spell) -> Unit) {
    MutedText("Does the spell change numbers on the sheet while it lasts, like Mage Armor or Haste? It shows on the Effects tab, and is put on you when you cast it.")
    val e = s.effect
    SwitchRow("It changes the sheet", null, e != null) { set(s.copy(effect = if (it) Effect("", "") else null)) }
    if (e == null) return
    fun eff(n: Effect) = set(s.copy(effect = n))
    Stepper("Armor Class", e.ac, -5..10, { eff(e.copy(ac = it)) }, { if (it > 0) "+$it" else "$it" })
    Stepper("Speed (feet)", e.speed / 5, -12..12, { eff(e.copy(speed = it * 5)) }, { if (it > 0) "+${it * 5}" else "${it * 5}" })
    TextInput("Dice added to attack rolls", e.attackDice ?: "", { eff(e.copy(attackDice = it.ifBlank { null })) }, hint = "1d4, or -1d4")
    TextInput("Dice added to saving throws", e.saveDice ?: "", { eff(e.copy(saveDice = it.ifBlank { null })) }, hint = "1d4, or -1d4")
    val tests = (TEST_TOKENS - listOf("concentration", "save:death")).map { it to testName(it) } + ("attackedBy" to "attacks against you")
    MutedText("Advantage on")
    ChipPick(tests, e.adv) { eff(e.copy(adv = e.adv.flip(it))) }
    MutedText("Disadvantage on")
    ChipPick(tests, e.dis) { eff(e.copy(dis = e.dis.flip(it))) }
    DamageTypes("Resistance to", e.resist) { eff(e.copy(resist = it)) }
    SwitchRow("Usually cast on yourself", "The app then proposes to put it on you.", e.self) { eff(e.copy(self = it)) }
}

@Composable
private fun ListsStep(s: Spell, rules: Rules, set: (Spell) -> Unit) {
    MutedText("Which classes have this spell on their list? A subclass can also give it, without it being on a list.")
    val names = (rules.classes.values.map { it.name } + spellClassNames(rules) + s.classes).distinct()
    ChipPick(names.map { it to it }, s.classes) { set(s.copy(classes = s.classes.flip(it))) }
}

/** Classes that have a real spell list in the rules, also when the class itself isn't in the app. */
private fun spellClassNames(rules: Rules): List<String> = rules.spells.flatMap { it.classes }.groupingBy { it }.eachCount().filter { it.value >= 20 }.keys.sorted()

// ---- Items ----

@Composable
private fun DetailsStep(h: Homebrew, set: (Homebrew) -> Unit) {
    val i = h.item!!
    fun item(n: app.spellbook.core.Equipment) = set(h.copy(item = n))
    when {
        i.weaponType != null -> {
            Segmented(listOf("simple" to "Simple weapon", "martial" to "Martial weapon"), i.weaponType) { item(i.copy(weaponType = it)) }
            val w = i.weaponParts
            val props = i.properties?.split(", ")?.filter { it.isNotEmpty() } ?: emptyList()
            TextInput("Damage", w.dice, { item(i.withWeapon(w.copy(dice = it))) }, hint = "1d8")
            SelectField("Damage type", w.type, DAMAGE_TYPES, { it }, { item(i.withWeapon(w.copy(type = it))) }, Modifier.fillMaxWidth())
            MutedText("Properties")
            ChipPick(WEAPON_PROPERTIES.map { it to it }, props) { p ->
                val n = i.copy(properties = props.flip(p).joinToString(", ").ifEmpty { null })
                item(if (p == "Versatile") n.withWeapon(w.copy(twoHanded = if (p in props) "" else w.dice)) else n)
            }
            if ("Versatile" in props) TextInput("Damage with two hands", w.twoHanded, { item(i.withWeapon(w.copy(twoHanded = it))) }, hint = "1d10")
            MutedText("Ammunition makes it a ranged weapon (Dexterity). Finesse uses the better of Strength and Dexterity.")
            Stepper("Bonus to attack and damage with it", i.weaponBonus, 0..5, { item(i.copy(weaponBonus = it)) }, { "+$it" })
        }
        i.armorType == "shield" -> Stepper("Armor Class it adds", i.shieldBonus ?: 2, 1..10, { item(i.copy(shieldBonus = it, ac = "$it")) }, { "+$it" })
        i.armorType != null -> {
            Stepper("Armor Class", i.armorBase ?: 11, 10..30, { item(i.copy(armorBase = it)) })
            Segmented(listOf(99 to "+ Dexterity", 2 to "+ Dexterity (max 2)", 0 to "No Dexterity"), i.dexMax) { item(i.copy(dexMax = it)) }
            Stepper("Strength needed", i.strength ?: 0, 0..20, { item(i.copy(strength = it.takeIf { n -> n > 0 })) }, { if (it == 0) "None" else "$it" })
            SwitchRow("Disadvantage on Stealth", null, i.stealthDisadvantage) { item(i.copy(stealthDisadvantage = it)) }
        }
        else -> MutedText("Nothing to fill in here: this isn't a weapon or armour. To change that, go back and choose another kind of item.")
    }
}

@Composable
private fun ItemBonusStep(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val i = h.item!!
    fun item(n: app.spellbook.core.Equipment) = set(h.copy(item = n))
    SwitchRow("Needs attunement", "It only works while attuned. Without this it works while equipped.", i.attunement) { item(i.copy(attunement = it)) }
    BonusEditor(i.bonuses, rules) { item(i.copy(bonuses = it)) }
    var defences by remember { mutableStateOf(i.resist.isNotEmpty() || i.immune.isNotEmpty() || i.vulnerable.isNotEmpty()) }
    SwitchRow("Resistance or Immunity", null, defences) { defences = it; if (!it) item(i.copy(resist = emptyList(), immune = emptyList(), vulnerable = emptyList())) }
    if (defences) {
        DamageTypes("Half damage from", i.resist) { item(i.copy(resist = it)) }
        DamageTypes("No damage from", i.immune) { item(i.copy(immune = it)) }
        DamageTypes("Double damage from", i.vulnerable) { item(i.copy(vulnerable = it)) }
    }
    SwitchRow("Works as a spellcasting focus", "For spells with a Material component without a price.", i.focus) { item(i.copy(focus = it)) }
    TextInput("What else it does (optional)", i.text, { item(i.copy(text = it)) }, lines = 4)
}

@Composable
private fun ChargesStep(h: Homebrew, set: (Homebrew) -> Unit) {
    val i = h.item!!
    val c = i.charges
    fun ch(n: ItemCharges?) = set(h.copy(item = i.copy(charges = n)))
    SwitchRow("It has charges or limited uses", "The app counts them, on the Items tab.", c != null) { ch(if (it) ItemCharges(3) else null) }
    if (c == null) return
    Stepper("Charges or uses", c.max, 1..100, { ch(c.copy(max = it)) })
    MutedText("They come back")
    Segmented(listOf(RESET_LONG to "Long rest (dawn)", RESET_SHORT to "Short or long rest", RESET_NONE to "Never"), c.reset) { ch(c.copy(reset = it, regain = c.regain.takeIf { _ -> it != RESET_NONE })) }
    if (c.reset != RESET_NONE) TextInput("How many come back (empty = all)", c.regain ?: "", { ch(c.copy(regain = it.ifBlank { null })) }, hint = "1d6 + 1")
}

// ---- Feats, backgrounds, species ----

@Composable
private fun FeatStep(h: Homebrew, set: (Homebrew) -> Unit) {
    val f = h.feat!!
    TextInput("What the feat does", f.text, { set(h.copy(feat = f.copy(text = it))) }, lines = 4)
    val ai = f.abilityIncrease
    SwitchRow("Raises an ability score", "You choose which one when you take the feat.", ai != null) {
        set(h.copy(feat = f.copy(abilityIncrease = if (it) AbilityIncrease(1, JsonPrimitive("any")) else null)))
    }
    if (ai != null) {
        val from = ai.options()
        MutedText("Choose from")
        ChipPick(ABILITY_OPTIONS, from) { k ->
            val n = ABILITIES.filter { it in from.flip(k) }
            if (n.isNotEmpty()) set(h.copy(feat = f.copy(abilityIncrease = ai.copy(from = JsonArray(n.map(::JsonPrimitive))))))
        }
    }
    MutedText("Fixed bonuses, limited uses, dice and spells come on the next page.")
}

@Composable
private fun FeatPick(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val b = h.background!!
    MutedText("A background gives one origin feat.")
    for (f in rules.feats.filter { it.origin }.sortedBy { it.name }) ChoiceWithText(b.feat == f.name, f.name, f.text) { set(h.copy(background = b.copy(feat = f.name))) }
    MutedText("Your own origin feats are in this list too.")
}

@Composable
private fun BackgroundSkills(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val b = h.background!!
    MutedText("Choose two skills: ${b.skills.size}/2")
    ChipPick(rules.skillNames.map { it to it }, b.skills) { if (it in b.skills || b.skills.size < 2) set(h.copy(background = b.copy(skills = b.skills.flip(it)))) }
    TextInput("Tool proficiency (optional)", b.tool ?: "", { set(h.copy(background = b.copy(tool = it.ifBlank { null }))) }, hint = "Calligrapher's Supplies")
}

private const val SKILL_TRAIT = "Skill Training"
private const val FEAT_TRAIT = "Origin Feat"

@Composable
private fun SpeciesExtras(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val r = h.species!!
    // Kept as traits, the way the species in the books have them
    val skill = r.traits.find { it.skillGrant != null }
    val count = skill?.skillGrant?.count ?: 0
    val from = skill?.skillGrant?.options(rules.skillNames) ?: rules.skillNames
    fun skills(n: Int, list: List<String>) {
        val rest = r.traits.filter { it.skillGrant == null }
        val all = list.size == rules.skillNames.size
        val t = Feature(SKILL_TRAIT, text = "Proficiency in $n ${if (n == 1) "skill" else "skills"} of your choice" + (if (all) "." else ": ${list.joinToString()}."),
            skillGrant = Choice("skills", n, if (all) JsonPrimitive("any") else JsonArray(list.map(::JsonPrimitive))))
        set(h.copy(species = r.copy(traits = if (n == 0) rest else listOf(t) + rest)))
    }
    Stepper("Skills the player chooses", count, 0..4, { skills(it, from) })
    if (count > 0) {
        MutedText("From these skills")
        ChipPick(rules.skillNames.map { it to it }, from) { k -> val n = rules.skillNames.filter { it in from.flip(k) }; if (n.size >= count) skills(count, n) }
    }
    val feat = r.traits.any { it.featGrant != null }
    SwitchRow("An origin feat", "The player chooses one at level 1.", feat) { on ->
        val rest = r.traits.filter { it.featGrant == null }
        set(h.copy(species = r.copy(traits = if (on) rest + Feature(FEAT_TRAIT, text = "You have an origin feat of your choice.", featGrant = FeatGrant(true, 1)) else rest)))
    }
    MutedText("Darkvision, resistances, fixed skills and everything else come on the next page.")
}

// ---- Classes and subclasses ----

@Composable
private fun ClassTraining(c: ClassDef, rules: Rules, set: (ClassDef) -> Unit) {
    MutedText("Weapons it is trained with")
    ChipPick(WEAPON_OPTIONS, c.weapons) { set(c.copy(weapons = c.weapons.flip(it))) }
    MutedText("Armour it is trained with")
    ChipPick(ARMOUR_OPTIONS, c.armor) { set(c.copy(armor = c.armor.flip(it))) }
    val sc = c.skillChoices ?: Choice("skills", 2)
    val from = sc.options(rules.skillNames)
    Stepper("Skills you choose at level 1", sc.count, 0..6, { set(c.copy(skillChoices = sc.copy(count = it))) })
    MutedText("From these skills (${from.size} chosen)")
    SmallButton(if (from.size == rules.skillNames.size) "None" else "All skills", { set(c.copy(skillChoices = sc.copy(from = if (from.size == rules.skillNames.size) null else JsonPrimitive("any")))) }, color = Ink)
    ChipPick(rules.skillNames.map { it to it }, from) { k ->
        set(c.copy(skillChoices = sc.copy(from = JsonArray(rules.skillNames.filter { it in from.flip(k) }.map(::JsonPrimitive)))))
    }
}

@Composable
private fun ClassCasting(c: ClassDef, rules: Rules, set: (ClassDef) -> Unit) {
    val cast = c.casting ?: Casting()
    for ((k, title, text) in listOf(
        Triple(CAST_NONE, "No spells", "Like a Fighter or Rogue."),
        Triple(CAST_HALF, "Half caster", "Like a Paladin or Ranger: spells up to level 5."),
        Triple(CAST_FULL, "Full caster", "Like a Wizard or Cleric: spells up to level 9."),
    )) ChoiceWithText(cast.kind == k, title, text) {
        set(c.copy(casting = Casting(k, if (k == CAST_FULL) 3 else 0), spellbook = c.spellbook && k != CAST_NONE, spellList = if (k == CAST_NONE) emptyList() else c.spellList, extraSpells = if (k == CAST_NONE) emptyList() else c.extraSpells))
    }
    if (cast.kind == CAST_NONE) return
    SelectField("Spellcasting ability", c.spellAbility, ABILITIES, { ABILITY_NAME.getValue(it) }, { set(c.copy(spellAbility = it)) }, Modifier.fillMaxWidth())
    Stepper("Cantrips at level 1", cast.cantrips, 0..6, { set(c.copy(casting = cast.copy(cantrips = it))) })
    if (cast.cantrips > 0) MutedText("One more at level 4 and at level 10.")
    Section("Which spells")
    MutedText("Use the spell list of")
    ChipPick(spellClassNames(rules).map { it to it }, c.spellList) { set(c.copy(spellList = c.spellList.flip(it))) }
    MutedText("And these spells")
    SpellList("Add single spells", c.extraSpells, rules) { set(c.copy(extraSpells = it)) }
    MutedText("Your own spells can also name this class, on their last page.")
    Section("Preparing")
    Segmented(listOf(false to "From the whole list", true to "From a spellbook"), c.spellbook) { set(c.copy(spellbook = it)) }
    MutedText(if (c.spellbook) "Like a Wizard: 6 spells in the book at level 1 and 2 more each level." else "Like a Cleric: choose from the whole list after a long rest.")
}

@Composable
private fun SubclassSpells(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val s = h.subclass!!
    MutedText("Spells this subclass always has prepared, from the level you get them. They don't count against the number you can prepare. Leave this empty for a subclass without spells.")
    val rows = s.spells.toSortedMap().toList()
    for ((l, names) in rows) Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stepper("From level", l, 1..20, { n ->
                // Skip levels that have a row already
                val free = if (n > l) (n..20).firstOrNull { it !in s.spells } else (n downTo 1).firstOrNull { it !in s.spells }
                if (free != null) set(h.copy(subclass = s.copy(spells = s.spells - l + (free to names))))
            })
            SpellList("Choose spells", names, rules) { set(h.copy(subclass = s.copy(spells = s.spells + (l to it)))) }
            SmallButton("Remove this level", { set(h.copy(subclass = s.copy(spells = s.spells - l))) }, color = Danger)
        }
    }
    val next = (listOf(3, 5, 7, 9) + (1..20)).firstOrNull { it !in s.spells }
    if (next != null) Button({ set(h.copy(subclass = s.copy(spells = s.spells + (next to emptyList())))) }, Modifier.fillMaxWidth()) { Text("Add spells at a level") }
}

@Composable
private fun FeaturesStep(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    MutedText(when (h.kind) {
        HomebrewKind.SPECIES -> "The traits everyone of this species has."
        HomebrewKind.FEAT -> "Parts of the feat the app keeps track of: uses, dice, spells, bonuses. Leave this empty if the text says it all."
        HomebrewKind.CLASS -> "What the class gets at each level. Feats at 4, 8, 12, 16 and 19 and the subclass at level 3 are already there."
        else -> "What the subclass gets. Usually at levels 3, 6, 10 and 14."
    })
    val levels = h.cls != null || h.subclass != null
    // The two traits of the page before are changed there
    val fixed = h.allFeatures.filter { it.second.skillGrant != null || it.second.featGrant != null }
    FeatureList(h.allFeatures - fixed.toSet(), levels, if (h.subclass != null) 3 else 1, rules) { set(h.withFeatures(fixed + it)) }
}

@Composable
private fun EquipmentStep(h: Homebrew, rules: Rules, set: (Homebrew) -> Unit) {
    val text = h.cls?.equipment ?: h.background?.equipment
    val options = remember(text) { rules.startOptions(text) }
    val a = options.firstOrNull { it.items.isNotEmpty() || options.size > 1 }
    val items = a?.items?.map { it.name to it.qty } ?: emptyList()
    // Remembered: with gold alone, the text can't say which of the two fields it came from
    var gp by remember { mutableStateOf(a?.gp ?: 0) }
    var orGp by remember { mutableStateOf(options.lastOrNull { it !== a }?.gp ?: 0) }
    fun put(list: List<Pair<String, Int>>, gold: Int, only: Int) {
        gp = gold
        orGp = only
        val t = equipmentText(list, gold, only)
        set(h.copy(cls = h.cls?.copy(equipment = t), background = h.background?.copy(equipment = t)))
    }
    MutedText("What a new character starts with. You can leave this empty.")
    for ((n, q) in items) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Stepper(n, q, 1..50, { v -> put(items.map { if (it.first == n) n to v else it }, gp, orGp) }) }
        TextButton({ put(items.filter { it.first != n }, gp, orGp) }) { Text("Remove", color = Danger) }
    }
    var adding by remember { mutableStateOf(false) }
    OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("Add an item") }
    IntField("Gold with it (gp)", gp, { put(items, it.coerceIn(0, 100000), orGp) })
    IntField("Or only gold instead (gp)", orGp, { put(items, gp, it.coerceIn(0, 100000)) })
    if (adding) {
        var query by remember { mutableStateOf("") }
        val names = remember(rules) { rules.startingItemNames() }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add an item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextInput("Search", query, { query = it })
                    val found = names.filter { it.contains(query.trim(), ignoreCase = true) && items.none { i -> i.first == it } }.take(8)
                    for (n in found) ChoiceButton(false, n, { put(items + (n to 1), gp, orGp); adding = false }, Modifier.fillMaxWidth())
                    if (found.isEmpty()) MutedText("Nothing found. Make the item in Homebrew first.")
                }
            },
            confirmButton = { TextButton({ adding = false }) { Text("Close") } },
        )
    }
}

// ---- The last page ----

@Composable
fun HomebrewSummary(h: Homebrew, rules: Rules, warnings: List<String>) {
    Text(h.name.ifBlank { "No name yet" }, style = MaterialTheme.typography.titleLarge)
    for (w in warnings) Text(w, color = Warn, style = MaterialTheme.typography.bodySmall)
    for ((t, v) in h.summaryLines(rules)) InfoCard(t, v)
    for ((l, f) in h.allFeatures) InfoCard(f.name, listOf(f.shortText(), f.text ?: "").distinct().filter { it.isNotBlank() }.joinToString("\n"), if (h.cls != null || h.subclass != null) "level $l" else null)
    Panel {
        Text("Where do I find it?", fontWeight = FontWeight.SemiBold)
        MutedText(when (h.kind) {
            HomebrewKind.SPELL -> "With the other spells of its classes: when you level up, prepare spells, or learn one for your spellbook."
            HomebrewKind.ITEM -> "On the Items tab of a character: Add item, and search for its name. Equip it there, and attune if it needs that."
            HomebrewKind.FEAT -> "When a character chooses a feat: at level up, or an origin feat in a background."
            HomebrewKind.BACKGROUND, HomebrewKind.SPECIES, HomebrewKind.CLASS -> "When you make a new character."
            HomebrewKind.SUBCLASS -> "When a character of that class reaches level 3."
        })
    }
}

private fun Homebrew.summaryLines(rules: Rules): List<Pair<String, String>> = buildList {
    fun line(t: String, v: String?) { if (!v.isNullOrBlank()) add(t to v) }
    fun names(l: List<String>) = l.joinToString { ABILITY_NAME[it] ?: it }
    spell?.let { s ->
        line(if (s.level == 0) "Cantrip" else "Level ${s.level} spell", listOfNotNull(s.school, s.time, s.range, s.duration, if (s.ritual) "Ritual" else null).joinToString(" · "))
        line("Components", s.components)
        line("Effect", s.text)
        line("With a higher slot", s.higher)
        s.dice?.let { d -> line("Dice", listOfNotNull(if (d.attack) "spell attack" else d.save?.let { "${ABILITY_NAME[it]} save" }, d.damage.ifBlank { null }?.let { "$it ${if (d.heal) "healing" else d.type}" },
            if (d.addMod) "+ spellcasting modifier" else null, d.perLevel.ifBlank { null }?.let { "+$it per higher slot level" }).joinToString(" · ")) }
        s.effect?.let { e -> line("While it lasts", (listOfNotNull(if (e.ac != 0) "AC ${if (e.ac > 0) "+" else ""}${e.ac}" else null, if (e.speed != 0) "Speed ${if (e.speed > 0) "+" else ""}${e.speed}" else null,
            e.attackDice?.let { "$it on attacks" }, e.saveDice?.let { "$it on saves" }) + e.adv.map { "Advantage: ${testName(it)}" } + e.dis.map { "Disadvantage: ${testName(it)}" } + e.resist.map { "resist $it" }).joinToString(" · ")) }
        line("Spell lists", s.classes.joinToString())
    }
    item?.let { i ->
        line("Item", listOfNotNull(i.itemType, i.rarity, if (i.attunement) "needs attunement" else null, if (i.weight > 0) "${fmtNum(i.weight)} lb" else null, i.cost.ifBlank { null }, if (i.focus) "spellcasting focus" else null).joinToString(" · "))
        line("Weapon", i.damage?.let { listOfNotNull(it, i.properties).joinToString(" · ") })
        if (i.armorBase != null) line("Armour", "AC ${i.armorBase}" + when (i.dexMax) { 0 -> ""; 2 -> " + Dexterity (max 2)"; else -> " + Dexterity" })
        if (i.shieldBonus != null) line("Shield", "+${i.shieldBonus} AC")
        line("Counted by the app", i.effectLines().joinToString(" · "))
        line("Charges", i.charges?.let { "${it.max}, ${it.resetText}" })
        line("Text", i.text)
    }
    feat?.let { f ->
        line("Feat", listOfNotNull(if (f.origin) "origin feat" else "from level ${f.minLevel}", f.prerequisite, if (f.repeatable) "repeatable" else null).joinToString(" · "))
        line("Text", f.text)
        line("Ability score", f.abilityIncrease?.let { "+${it.amount} to one of: ${names(it.options())}" })
    }
    background?.let { b ->
        line("Abilities", names(b.abilities)); line("Skills", b.skills.joinToString()); line("Tool", b.tool); line("Feat", b.feat); line("Starting equipment", b.equipment)
    }
    species?.let { r -> line("Species", "${r.size} · Speed ${r.speed} feet") }
    cls?.let { c ->
        line("Class", "Hit Die d${c.hitDie} · saves: ${names(c.saveProficiencies)}")
        line("Training", (c.weapons.map { "$it weapons" } + c.armor.map { if (it == "shield") "shields" else "$it armour" }).joinToString())
        c.skillChoices?.let { line("Skills", "${it.count} from: ${it.options(rules.skillNames).let { o -> if (o.size == rules.skillNames.size) "any" else o.joinToString() }}") }
        val k = c.casting ?: Casting()
        line("Spellcasting", when (k.kind) { CAST_FULL -> "Full caster"; CAST_HALF -> "Half caster"; else -> "None" } +
            if (k.kind == CAST_NONE) "" else " with ${ABILITY_NAME[c.spellAbility]} · ${k.cantrips} cantrips · " + (c.spellList.map { "$it list" } + c.extraSpells).joinToString())
        line("Starting equipment", c.equipment)
    }
    subclass?.let { s ->
        line("Subclass of", rules.classes[of]?.name ?: "a class that isn't in the app now")
        line("In one line", s.note)
        for ((l, n) in s.spells.toSortedMap()) if (n.isNotEmpty()) line("Spells from level $l", n.joinToString())
    }
}
