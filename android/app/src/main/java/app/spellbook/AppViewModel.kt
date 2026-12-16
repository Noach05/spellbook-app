package app.spellbook

import android.app.Application
import android.content.Context
import android.content.res.AssetManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.spellbook.core.Character
import app.spellbook.core.CharacterStore
import app.spellbook.core.DdbException
import app.spellbook.core.DdbImport
import app.spellbook.core.FileCharacterStore
import app.spellbook.core.RemoteBackend
import app.spellbook.core.RuleSource
import app.spellbook.core.Rules
import app.spellbook.core.RulesLoader
import app.spellbook.core.ddbId
import app.spellbook.core.fetchDdb
import app.spellbook.core.fetchDdbPicture
import app.spellbook.core.importDdb
import app.spellbook.ui.savePortrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import app.spellbook.core.Homebrew
import app.spellbook.core.HomebrewKind
import app.spellbook.core.HomebrewStore
import app.spellbook.core.IncomingItem
import app.spellbook.core.Resolve
import app.spellbook.core.nameTaken
import app.spellbook.core.renamedUse
import app.spellbook.core.resolveIncoming
import app.spellbook.core.withHomebrew

/** Rule packs bundled by the build (app/build.gradle.kts, copyRules) under assets/rules/<pack>/. */
class AssetRuleSource(private val assets: AssetManager, private val root: String = "rules") : RuleSource {
    override fun list(path: String): List<String> =
        runCatching { assets.list(if (path.isEmpty()) root else "$root/$path")?.toList() }.getOrNull() ?: emptyList()

    override fun read(path: String): String? =
        runCatching { assets.open("$root/$path").bufferedReader().use { it.readText() } }.getOrNull()
}

enum class Screen { LIST, CREATE, LEVEL_UP, SHEET, HOMEBREW, HOMEBREW_EDIT }

/** Where characters (and rules) come from. LOCAL works offline; SERVER uses the Spring Boot backend like the PWA. */
enum class StorageMode { LOCAL, SERVER }

/** DARK and LIGHT are the app's two palettes; SYSTEM follows the phone's dark mode. */
enum class ThemeMode { DARK, LIGHT, SYSTEM }

/**
 * User settings, stored in SharedPreferences. [books]: ids of the source books that are on; only the SRD at first.
 * [ownershipTold]: the player has confirmed the "only books you own" message.
 */
data class Settings(
    val mode: StorageMode,
    val serverUrl: String,
    val theme: ThemeMode = ThemeMode.DARK,
    val books: Set<String> = setOf("SRD5.5"),
    val ownershipTold: Boolean = false,
    /** Check and use up Material components when casting. */
    val components: Boolean = true,
    /** The player has been told about that setting (at the first spell). */
    val componentsTold: Boolean = false,
)

/** App state: the same pieces as the PWA's top-level App component (rules, characters, current character, view, level goal). */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var settings by mutableStateOf(
        Settings(
            mode = runCatching { StorageMode.valueOf(prefs.getString("mode", null) ?: "LOCAL") }.getOrDefault(StorageMode.LOCAL),
            // 10.0.2.2 is the PC running the emulator. On a real phone use the PC's Wi-Fi address.
            serverUrl = prefs.getString("serverUrl", null) ?: "http://10.0.2.2:8080",
            theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", null) ?: "DARK") }.getOrDefault(ThemeMode.DARK),
            books = prefs.getStringSet("books", null)?.toSet() ?: setOf("SRD5.5"),
            ownershipTold = prefs.getBoolean("ownershipTold", false),
            components = prefs.getBoolean("components", true),
            componentsTold = prefs.getBoolean("componentsTold", false),
        ),
    )
        private set
    /** The rules from the books that are on, with the homebrew. */
    var rules by mutableStateOf<Rules?>(null)
        private set
    /** Everything in the app, also from books that are off, with the homebrew: for Settings and [missing]. */
    var allRules by mutableStateOf<Rules?>(null)
        private set
    /** The same without homebrew. */
    var officialRules by mutableStateOf<Rules?>(null)
        private set
    /** What the player made. Always on this device, also with a backend server. */
    var homebrew by mutableStateOf<List<Homebrew>>(emptyList())
        private set
    /** What is being made or changed in the builder, and the page it is on. */
    var draft by mutableStateOf<Homebrew?>(null)
    var draftStep by mutableStateOf(0)
    var chars by mutableStateOf<List<Character>>(emptyList())
        private set
    var cur by mutableStateOf<Character?>(null)
        private set
    var screen by mutableStateOf(Screen.LIST)
        private set
    var loading by mutableStateOf(true)
        private set
    /** Message shown in a banner (load or save failures). */
    var error by mutableStateOf<String?>(null)
    private var goal = 0

    private var store: CharacterStore = makeStore(settings)
    private val homebrewStore = HomebrewStore(File(app.filesDir, "homebrew"))

    init { load() }

    private fun makeStore(s: Settings): CharacterStore = when (s.mode) {
        StorageMode.LOCAL -> FileCharacterStore(File(getApplication<Application>().filesDir, "characters"))
        StorageMode.SERVER -> RemoteBackend(s.serverUrl)
    }

    fun load() {
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val (r, cs, hb) = withContext(Dispatchers.IO) {
                    val s = store
                    val r = if (s is RemoteBackend) Rules.parse(s.rulesJson())
                    else RulesLoader(AssetRuleSource(getApplication<Application>().assets), BuildConfig.RULES_PACKS.split(",")).load()
                    Triple(r, s.all(), homebrewStore.all())
                }
                officialRules = r
                homebrew = hb
                mergeRules()
                chars = cs
            } catch (e: Exception) {
                error = when (settings.mode) {
                    StorageMode.SERVER -> "Could not reach the backend at ${settings.serverUrl}. Is it running? (${e.message})"
                    StorageMode.LOCAL -> "Could not load rules or characters: ${e.message}"
                }
            } finally {
                loading = false
            }
        }
    }

    fun updateSettings(s: Settings) {
        prefs.edit().putString("mode", s.mode.name).putString("serverUrl", s.serverUrl)
            .putString("theme", s.theme.name).putStringSet("books", s.books).putBoolean("ownershipTold", s.ownershipTold)
            .putBoolean("components", s.components).putBoolean("componentsTold", s.componentsTold).apply()
        val old = settings
        settings = s
        if (old.mode == s.mode && old.serverUrl == s.serverUrl) { // nothing to reload
            if (old.books != s.books) mergeRules()
            return
        }
        store = makeStore(s)
        cur = null
        screen = Screen.LIST
        rules = null
        chars = emptyList()
        load()
    }

    private fun mergeRules() {
        val r = officialRules ?: return
        allRules = r.withHomebrew(homebrew)
        rules = r.onlyBooks(settings.books).withHomebrew(homebrew)
    }

    // ---- Homebrew ----

    fun openHomebrew() { screen = Screen.HOMEBREW }
    fun newHomebrew(kind: HomebrewKind) = edit(Homebrew.blank(kind, UUID.randomUUID().toString()))
    fun editHomebrew(h: Homebrew) = edit(h)
    private fun edit(h: Homebrew) { draft = h; draftStep = 0; screen = Screen.HOMEBREW_EDIT }
    fun closeDraft() { draft = null; screen = Screen.HOMEBREW }

    fun copyHomebrew(h: Homebrew) {
        val all = officialRules ?: return
        val c = h.copy(id = UUID.randomUUID().toString())
        val name = generateSequence(2) { it + 1 }.map { "${h.name.take(50)} ($it)" }.first { !nameTaken(c, it, all, homebrew) }
        edit(c.withName(name))
    }

    fun saveDraft() {
        val h = draft?.let { it.withName(it.name.trim()) } ?: return
        keepHomebrew(listOf(h))
        closeDraft()
    }

    /** Saves [list]; when one got another name, the rest of the homebrew and the characters follow. */
    private fun keepHomebrew(list: List<Homebrew>) {
        var all = homebrew
        var people = chars
        for (h in list) {
            val old = all.find { it.id == h.id }
            all = all.filter { it.id != h.id } + h
            if (old != null && old.name != h.name) {
                all = all.map { if (it.id == h.id) it else it.renamedUse(h.kind, old.name, h.name) }
                people = people.map { it.renamedUse(h.kind, old.name, h.name) }
            }
        }
        val changed = all.filter { it !in homebrew }
        val moved = people.filter { it !in chars }
        homebrew = all.sortedBy { it.name.lowercase() }
        chars = people
        cur = cur?.let { c -> people.find { it.id == c.id } ?: c }
        mergeRules()
        val s = store
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { changed.forEach(homebrewStore::save); moved.forEach(s::save) } } catch (e: Exception) { error = "Saving failed: ${e.message}" }
        }
    }

    fun addShared(items: List<IncomingItem>, choices: Map<String, Resolve>) {
        val all = officialRules ?: return
        keepHomebrew(resolveIncoming(items, choices, all, homebrew) { UUID.randomUUID().toString() })
    }

    fun deleteHomebrew(h: Homebrew) {
        homebrew = homebrew.filter { it.id != h.id }
        mergeRules()
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { homebrewStore.delete(h.id) } } catch (e: Exception) { error = "Deleting failed: ${e.message}" }
        }
    }

    /** Shows the change at once and writes it in the background. */
    fun save(c: Character) {
        cur = c
        chars = (chars.filter { it.id != c.id } + c)
        val s = store
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { s.save(c) } } catch (e: Exception) { error = "Saving failed: ${e.message}" }
        }
    }

    fun delete(id: String) {
        chars = chars.filter { it.id != id }
        if (cur?.id == id) cur = null
        val s = store
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { s.delete(id) } } catch (e: Exception) { error = "Deleting failed: ${e.message}" }
        }
    }

    /** What [c] uses from books that are off: name -> books. */
    fun missing(c: Character): Map<String, List<String>> = allRules?.missing(c, settings.books) ?: emptyMap()

    // ---- Import from D&D Beyond ----

    /** True while a character is being downloaded. */
    var importing by mutableStateOf(false)
        private set
    /** What went wrong with the last import, for the import dialog. */
    var importError by mutableStateOf<String?>(null)
    /** A downloaded character waiting for the player's OK. */
    var imported by mutableStateOf<DdbImport?>(null)

    /** The picture that came with [imported]. */
    var importedPicture by mutableStateOf<ByteArray?>(null)
        private set

    fun importDdb(link: String) {
        val all = allRules ?: return
        val id = ddbId(link)
        if (id == null) { importError = "That isn't a D&D Beyond character link. It looks like dndbeyond.com/characters/12345678."; return }
        importing = true
        importError = null
        viewModelScope.launch {
            try {
                val (got, picture) = withContext(Dispatchers.IO) {
                    val got = importDdb(fetchDdb(id), all) { UUID.randomUUID().toString() }
                    got to got.portraitUrl?.let(::fetchDdbPicture)
                }
                importedPicture = picture
                imported = got
            } catch (e: DdbException) {
                importError = e.message
            } catch (e: Exception) {
                importError = "This character could not be read (${e.message ?: e.javaClass.simpleName})."
            } finally {
                importing = false
            }
        }
    }

    /** A character imported from the same D&D Beyond character before. */
    fun importedBefore(c: Character): Character? = c.ddbId?.let { id -> chars.find { it.ddbId == id } }

    /** Saves the imported character and opens it; with [replace] it takes that one's place and keeps a portrait set in the app. */
    fun keepImported(c: Character, replace: Character? = null) {
        val id = replace?.id ?: c.id
        val picture = importedPicture
        val portrait = replace?.portrait ?: picture?.let { savePortrait(getApplication(), id) { it.inputStream() } }
        val done = c.copy(id = id, portrait = portrait)
        imported = null
        importedPicture = null
        save(done)
        open(done)
    }

    fun open(c: Character) { cur = c; screen = Screen.SHEET }
    fun goList() { screen = Screen.LIST }
    fun newCharacter() { screen = Screen.CREATE }

    /** From the creator: a level 0 character, then level-up runs 1..[level]. Nothing is saved until level 1 is done. */
    fun startCreated(c: Character, level: Int) { cur = c; goal = level; screen = Screen.LEVEL_UP }

    fun levelUp() { val c = cur ?: return; goal = c.level + 1; screen = Screen.LEVEL_UP }

    fun finishLevel(c: Character) {
        save(c)
        screen = if (c.level < goal) Screen.LEVEL_UP else Screen.SHEET
    }
}
