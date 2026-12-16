package app.spellbook.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.text.DecimalFormat
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

// What needs Java. The browser version of these functions is PlatformJs.kt in android/web-core: change both together.

/** "1,234.5": grouping separators, at most two decimals. */
internal fun fmtDecimal(d: Double): String = DecimalFormat("#,##0.##").format(d)

internal fun toBase64Url(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
/** Null when [s] is not base64url. */
internal fun fromBase64Url(s: String): ByteArray? = runCatching { Base64.getUrlDecoder().decode(s) }.getOrNull()

internal fun deflate(b: ByteArray): ByteArray {
    val d = Deflater(9, true)
    d.setInput(b)
    d.finish()
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (!d.finished()) out.write(buf, 0, d.deflate(buf))
    d.end()
    return out.toByteArray()
}

/** Null when [b] is damaged or incomplete. Throws [TooLarge] when the result is more than [max] bytes. */
internal fun inflate(b: ByteArray, max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val inf = Inflater(true)
    try {
        inf.setInput(b)
        val buf = ByteArray(8192)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) return null
            out.write(buf, 0, n)
            if (out.size() > max) throw TooLarge()
        }
    } catch (e: DataFormatException) {
        return null
    } finally {
        inf.end()
    }
    return out.toByteArray()
}

class FileRuleSource(private val root: File) : RuleSource {
    override fun list(path: String): List<String> = File(root, path).list()?.toList() ?: emptyList()
    override fun read(path: String): String? = File(root, path).takeIf { it.isFile }?.readText()
}
