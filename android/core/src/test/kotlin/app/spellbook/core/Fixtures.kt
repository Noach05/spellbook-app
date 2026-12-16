package app.spellbook.core

import java.io.File

// The browser version is in android/web-core/src/jsTest.
/** Shared fixtures: the real rule packs in rules/ and golden characters in test resources. */
object Fixtures {
    val rulesDir = File(System.getProperty("rulesDir") ?: "../../rules")
    val hasExpanded get() = File(rulesDir, "expanded").isDirectory
    val srd: Rules by lazy { RulesLoader(FileRuleSource(rulesDir), listOf("srd")).load() }
    val all: Rules by lazy { RulesLoader(FileRuleSource(rulesDir), listOf("srd", "expanded")).load() }
    fun golden(name: String): Character =
        CharacterJson.decode(Fixtures::class.java.getResource("/golden/$name")!!.readText())
}
