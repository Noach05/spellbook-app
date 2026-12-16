package app.spellbook.core

import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import kotlin.test.*

/** Everything that reads or writes files. The other tests also run in JavaScript (android/web-core). */
class FilesTest {
    @Test fun `loader produces the backend keys`() {
        val json = RulesLoader(FileRuleSource(Fixtures.rulesDir), listOf("srd")).loadJson()
        for (k in listOf("classes/wizard", "spells/level-0", "spells/level-1", "races", "feats", "backgrounds", "skills", "_packs")) {
            assertTrue(k in json, "missing key $k")
        }
    }

    @Test fun `later pack replaces a record with the same name`() {
        val dir = kotlin.io.path.createTempDirectory("rules").toFile()
        File(dir, "a/feats").mkdirs(); File(dir, "b/feats").mkdirs()
        File(dir, "a/feats/feats.json").writeText("""[{"name":"X","text":"old"},{"name":"Y","text":"y"}]""")
        File(dir, "b/feats/feats.json").writeText("""[{"name":"X","text":"new"}]""")
        val r = RulesLoader(FileRuleSource(dir), listOf("a", "b", "missing")).load()
        assertEquals(listOf("Y", "X"), r.feats.map { it.name })
        assertEquals("new", r.feat("X")!!.text)
        assertEquals("b", r.feat("X")!!.pack)
        assertEquals(listOf("a", "b"), r.packs.map { it.id })
    }

    @Test fun `file store saves lists and deletes`() {
        val dir = kotlin.io.path.createTempDirectory("chars").toFile()
        val store = FileCharacterStore(dir)
        val c = Fixtures.golden("level4-evoker.json")
        store.save(c)
        assertEquals(listOf(c), store.all())
        store.delete(c.id)
        assertEquals(emptyList(), store.all())
    }

    @Test fun `saving and loading`() {
        val dir: File = Files.createTempDirectory("hb").toFile()
        val mine = HomebrewKind.entries.mapIndexed { i, k -> Homebrew.blank(k, "id$i").withName("Thing $i") }
        val store = HomebrewStore(dir)
        mine.forEach(store::save)
        assertEquals(mine.toSet(), store.all().toSet())
        store.delete("id0")
        File(dir, "broken.json").writeText("{")
        assertEquals(mine.size - 1, store.all().size)
        assertFailsWith<IllegalArgumentException> { store.delete("../x") }
        dir.deleteRecursively()
    }

    @Test fun `subclass files are complete, also for classes that aren't in the app yet`() {
        assumeTrue(Fixtures.hasExpanded)
        val spells = Fixtures.all.spells.map { it.name }.toSet()
        val levels = mapOf("artificer" to 3, "bard" to 3, "ranger" to 3, "rogue" to 3, "sorcerer" to 3, "warlock" to 3)
        for (f in Fixtures.rulesDir.resolve("expanded/subclass").listFiles()!!) {
            val s = Rules.json.decodeFromString(Subclass.serializer(), f.readText())
            assertTrue(s.source.isNotEmpty(), f.name)
            for (n in s.spells.values.flatten() + s.features.values.flatten().flatMap { it.spells }) assertTrue(n in spells, "${f.name}: $n")
            levels[f.name.substringBefore('-')]?.let { assertTrue(it in s.features, f.name) }
        }
        assertTrue("ranger" !in Fixtures.all.classes)
    }
}
