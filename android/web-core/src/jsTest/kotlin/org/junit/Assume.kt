package org.junit

/**
 * Stops a test that needs something that isn't here, like JUnit does. Kotlin's test reporter can't handle a test that is
 * skipped halfway, so it counts as passed and says so in the output; the same tests on the JVM show as skipped.
 */
object Assume {
    class Skipped : Throwable("skipped")
    fun assumeTrue(ok: Boolean) { if (!ok) throw Skipped() }
}

private fun isSkip(e: dynamic): Boolean = e is Assume.Skipped

@OptIn(ExperimentalStdlibApi::class)
@EagerInitialization
private val wrapped: dynamic = wrap(js("globalThis"), ::isSkip)

@Suppress("UNUSED_PARAMETER")
private fun wrap(g: dynamic, isSkip: (dynamic) -> Boolean): dynamic = js("""
    if (g.it) {
        var it = g.it;
        g.it = Object.assign(function (name, run) {
            return it(name, function () {
                try { return run.call(this) } catch (e) { if (!isSkip(e)) throw e; console.log('Skipped, needs the private rules: ' + name) }
            })
        }, it);
    }
""")
