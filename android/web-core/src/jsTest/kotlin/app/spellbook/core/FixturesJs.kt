package app.spellbook.core

@JsModule("fs")
@JsNonModule
private external object Fs {
    fun readFileSync(path: String, encoding: String): String
    fun readdirSync(path: String): Array<String>
    fun existsSync(path: String): Boolean
    fun statSync(path: String): dynamic
}

private fun env(name: String): String = js("process.env")[name] as? String ?: error("$name is not set: run the tests with Gradle")

/** The same fixtures as in core/, read with Node. */
object Fixtures {
    private val dir = env("RULES_DIR")
    val hasExpanded: Boolean get() = Fs.existsSync("$dir/expanded")
    private val source = object : RuleSource {
        override fun list(path: String) = "$dir/$path".let { p -> if (Fs.existsSync(p) && Fs.statSync(p).isDirectory() as Boolean) Fs.readdirSync(p).toList() else emptyList() }
        override fun read(path: String) = "$dir/$path".let { p -> if (Fs.existsSync(p)) Fs.readFileSync(p, "utf8") else null }
    }
    val srd: Rules by lazy { RulesLoader(source, listOf("srd")).load() }
    val all: Rules by lazy { RulesLoader(source, listOf("srd", "expanded")).load() }
    fun golden(name: String): Character = CharacterJson.decode(Fs.readFileSync(env("GOLDEN_DIR") + "/$name", "utf8"))
}
