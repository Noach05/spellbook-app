@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package app.spellbook.core

import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array
import kotlin.io.encoding.Base64

// The browser version of core/.../Platform.kt: change both together.

internal fun fmtDecimal(d: Double): String {
    val o: dynamic = js("({ maximumFractionDigits: 2, roundingMode: 'halfEven' })")
    return d.asDynamic().toLocaleString("en-US", o) as String
}

private val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
internal fun toBase64Url(b: ByteArray): String = BASE64.encode(b).trimEnd('=')
internal fun fromBase64Url(s: String): ByteArray? = runCatching { BASE64.decode(s) }.getOrNull()

@JsModule("fflate")
@JsNonModule
private external object Fflate {
    fun deflateSync(data: Uint8Array, opts: dynamic): Uint8Array
    class Inflate(ondata: (Uint8Array, Boolean) -> Unit) { fun push(chunk: Uint8Array, final: Boolean) }
}

private fun ByteArray.js() = unsafeCast<Int8Array>().let { Uint8Array(it.buffer, it.byteOffset, it.length) }

internal fun deflate(b: ByteArray): ByteArray {
    val out = Fflate.deflateSync(b.js(), js("({ level: 9 })"))
    return ByteArray(out.length) { out.asDynamic()[it].unsafeCast<Int>().toByte() }
}

/** In small pieces, so a code that unpacks to something huge is stopped in time. */
internal fun inflate(b: ByteArray, max: Int): ByteArray? {
    val parts = mutableListOf<Uint8Array>()
    var size = 0
    var done = false
    val inf = Fflate.Inflate { part, final -> parts += part; size += part.length; if (final) done = true }
    val bytes = b.js()
    var at = 0
    while (at < bytes.length) {
        val to = minOf(at + 1024, bytes.length)
        try { inf.push(bytes.subarray(at, to), to == bytes.length) } catch (e: Throwable) { return null }
        if (size > max) throw TooLarge()
        at = to
    }
    if (!done) return null
    val out = ByteArray(size)
    var i = 0
    for (p in parts) for (j in 0 until p.length) out[i++] = p.asDynamic()[j].unsafeCast<Int>().toByte()
    return out
}
