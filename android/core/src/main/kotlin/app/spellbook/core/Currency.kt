package app.spellbook.core

import kotlinx.serialization.Serializable
import java.text.DecimalFormat

/** Coins in display order, highest first. [cp] is the value in copper pieces. */
enum class Coin(val key: String, val cp: Int, val label: String) {
    PP("pp", 1000, "Platinum"),
    GP("gp", 100, "Gold"),
    EP("ep", 50, "Electrum"),
    SP("sp", 10, "Silver"),
    CP("cp", 1, "Copper");
}

/** Whole coin counts. Field names match the character JSON (`currency`). */
@Serializable
data class Wallet(val pp: Int = 0, val gp: Int = 0, val ep: Int = 0, val sp: Int = 0, val cp: Int = 0) {
    operator fun get(c: Coin): Int = when (c) {
        Coin.PP -> pp; Coin.GP -> gp; Coin.EP -> ep; Coin.SP -> sp; Coin.CP -> cp
    }

    fun with(c: Coin, n: Int): Wallet = when (c) {
        Coin.PP -> copy(pp = n); Coin.GP -> copy(gp = n); Coin.EP -> copy(ep = n)
        Coin.SP -> copy(sp = n); Coin.CP -> copy(cp = n)
    }

    fun add(c: Coin, n: Int): Wallet = with(c, this[c] + n)
}

@Serializable
data class Item(
    val id: String,
    val name: String,
    val qty: Int = 1,
    val weight: Double = 0.0,
    val equipped: Boolean = false,
    /** Attuned to this magic item (at most 3). */
    val attuned: Boolean = false,
    /** What the item does, for an imported one the rules don't have (Amulet of the Devout). */
    val bonus: ItemBonus? = null,
    /** What one is worth in gp, when it isn't the price in the rules (a 300 gp diamond). */
    val value: Double? = null,
    /** Can be used as a spellcasting focus, set by the player. */
    val focus: Boolean = false,
    /** Charges set by the player instead of the ones in the rules; `max` 0: none. */
    val charges: ItemCharges? = null,
    val chargesUsed: Int = 0,
)

/** Flat bonuses while the item is equipped, and attuned if [attunement]. */
@Serializable
data class ItemBonus(val ac: Int = 0, val save: Int = 0, val spellAttack: Int = 0, val spellDc: Int = 0, val attunement: Boolean = false)

fun totalCp(w: Wallet): Int = Coin.entries.sumOf { w[it] * it.cp }

/** "12.34 gp" (at most two decimals, grouping separators). */
fun fmtGp(cp: Int): String = DecimalFormat("#,##0.##").format(cp / 100.0) + " gp"

/** 50 coins weigh 1 lb. */
fun coinWeightLb(w: Wallet): Double = Coin.entries.sumOf { w[it] } / 50.0
fun itemsWeightLb(items: List<Item>): Double = items.sumOf { it.weight * it.qty }

/** From memory, VERIFY against the SRD. */
fun carryCapacityLb(str: Int): Int = 15 * str

fun gain(w: Wallet, n: Int, coin: Coin): Wallet = w.add(coin, n)

private val CHANGE_COINS = listOf(Coin.PP, Coin.GP, Coin.SP, Coin.CP)

/** Change is given in pp/gp/sp/cp (never electrum), largest coins first, using only coins worth less than [below]. */
private fun makeChange(w: Wallet, cpIn: Int, below: Int): Wallet {
    var out = w
    var cp = cpIn
    for (k in CHANGE_COINS) {
        if (k.cp >= below) continue
        val n = cp / k.cp
        out = out.add(k, n)
        cp -= n * k.cp
    }
    return out
}

/**
 * Pay a price in copper. Spends the smallest coins first, then breaks one larger coin and gives change.
 * Returns the new wallet, or null if there is not enough money.
 */
fun pay(wallet: Wallet, priceCp: Int): Wallet? {
    if (priceCp < 0 || totalCp(wallet) < priceCp) return null
    var w = wallet
    var rem = priceCp
    val asc = Coin.entries.reversed()
    for (k in asc) {
        val n = minOf(w[k], rem / k.cp)
        w = w.add(k, -n)
        rem -= n * k.cp
    }
    if (rem > 0) {
        // Every coin left is worth more than `rem` (see the greedy loop), and there is at least one.
        val k = asc.first { w[it] > 0 && it.cp >= rem }
        w = makeChange(w.add(k, -1), k.cp - rem, k.cp)
    }
    return w
}

/**
 * Convert [n] coins of one type into another. Moving up leaves any remainder in the original coin.
 * Returns the new wallet, or null if invalid.
 */
fun convert(wallet: Wallet, from: Coin, to: Coin, n: Int): Wallet? {
    if (from == to || n <= 0 || wallet[from] < n) return null
    val value = n * from.cp
    val give = value / to.cp
    if (give == 0) return null
    val used = give * to.cp / from.cp // always whole: coin values divide each other
    return wallet.add(from, -used).add(to, give)
}

/** Rewrite everything as pp/gp/sp/cp using the fewest coins. */
fun consolidate(wallet: Wallet): Wallet = makeChange(Wallet(), totalCp(wallet), Int.MAX_VALUE)

/** "3 gp · 2 sp", or "no coins". */
fun shownWallet(w: Wallet): String =
    Coin.entries.filter { w[it] != 0 }.joinToString(" · ") { "${w[it]} ${it.key}" }.ifEmpty { "no coins" }
