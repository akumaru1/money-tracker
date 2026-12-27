package com.akumaru.moneytracker

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akumaru.moneytracker.core.Categorizer
import com.akumaru.moneytracker.core.CimbStatement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Txn(
    val key: String,
    val date: String,          // yyyy-MM-dd
    val description: String,
    val merchant: String,
    val moneyOut: Double,
    val moneyIn: Double,
    val balance: Double,       // NaN if unknown
    val seq: Long,             // order of import, keeps same-day order as the bank's
    val category: String?,
    /**
     * Only for money-in transactions in the Refund category: key of the money-out
     * transaction it gives back. null = not looked for yet, "" = user chose not to link.
     */
    val refundOf: String? = null,
) {
    val isIncome: Boolean get() = moneyIn > 0 && moneyOut == 0.0
    val month: String get() = date.substring(0, 7)
    val amount: Double get() = if (isIncome) moneyIn else moneyOut
    /** Typed in by the user, not from a bank file. */
    val isManual: Boolean get() = key.startsWith(MANUAL_PREFIX)
}

/** Bank keys start with a date, so these never clash with an imported transaction. */
const val MANUAL_PREFIX = "manual|"

const val NEEDS_CATEGORY = "Needs category"
const val REFUND = "Refund"

/** Colours the user picked, by category name. Read by [categoryColor] while drawing. */
object CategoryColors {
    val custom = mutableStateMapOf<String, Int>()
    fun set(name: String, argb: Int) { custom[name] = argb }
    fun remove(name: String) { custom.remove(name) }
}

data class ImportResult(val added: Int, val skipped: Int, val needCategory: Int, val error: String? = null)

/** Payees from the first (Nov 2026) statement whose category was already confirmed. */
private val SEED_RULES = mapOf(
    "out:selera semenanjung" to "Food & Drinks",
    "out:nur fazilah ismalia" to "Food & Drinks",
    "out:siti sweet banana" to "Food & Drinks",
    "out:naim akmal bin nezir" to "Own transfer",
    "in:siti maslizah binti selam" to "Family",
    "in:encik lenesh kumar a/l selvakumar" to "Other income",
    "in:open dc sdn. bhd." to "Salary",
)

class MoneyViewModel(app: Application) : AndroidViewModel(app) {

    private val file = File(app.filesDir, "money.json")

    val txns = mutableStateListOf<Txn>()
    val learned = mutableStateMapOf<String, String>()
    /** Categories the user created, per side. */
    val customSpending = mutableStateListOf<String>()
    val customIncome = mutableStateListOf<String>()
    var lastImport by mutableStateOf<ImportResult?>(null)
    var busy by mutableStateOf(false)

    init {
        load()
        if (txns.any { it.isIncome && it.category == REFUND && it.refundOf == null }) { autoLinkAll(); save() }
    }

    // ------------------------------------------------------------------ queries

    fun months(): List<String> = txns.map { it.month }.distinct().sorted()

    fun inMonth(month: String): List<Txn> =
        txns.filter { it.month == month }.sortedWith(compareBy<Txn>({ it.date }, { it.seq }))

    fun uncategorized(): List<Txn> =
        txns.filter { it.category == null }.sortedWith(compareBy<Txn>({ it.date }, { it.seq }))

    fun spendingCategories(): List<String> = Categorizer.SPENDING + customSpending
    fun incomeCategories(): List<String> = Categorizer.INCOME + customIncome
    fun categoriesFor(income: Boolean) = if (income) incomeCategories() else spendingCategories()
    fun isCustom(name: String, income: Boolean) = name in (if (income) customIncome else customSpending)

    // ------------------------------------------------------------------ refunds & totals

    fun byKey(): Map<String, Txn> = txns.associateBy { it.key }

    /** Money-out key -> total refunded back to it. */
    fun refundTotals(): Map<String, Double> {
        val keys = byKey()
        val out = HashMap<String, Double>()
        for (t in txns) {
            val o = t.refundOf
            if (t.isIncome && t.category == REFUND && !o.isNullOrEmpty() && o in keys) {
                out[o] = (out[o] ?: 0.0) + t.moneyIn
            }
        }
        return out
    }

    /** True if this money-in is a refund linked to a purchase, so it isn't counted as money in. */
    fun isLinkedRefund(t: Txn, keys: Map<String, Txn> = byKey()): Boolean =
        t.isIncome && t.category == REFUND && !t.refundOf.isNullOrEmpty() && t.refundOf in keys

    /** Money out after refunds: a fully refunded purchase counts as 0. */
    fun netOut(t: Txn, refunds: Map<String, Double> = refundTotals()): Double =
        if (t.isIncome) 0.0 else (t.moneyOut - (refunds[t.key] ?: 0.0)).coerceAtLeast(0.0)

    /** Money out / money in of a month as shown in the charts (refunds cancelled out). */
    fun totalOut(month: String, refunds: Map<String, Double> = refundTotals()): Double =
        inMonth(month).sumOf { netOut(it, refunds) }

    fun totalIn(month: String, keys: Map<String, Txn> = byKey()): Double =
        inMonth(month).filter { it.isIncome && !isLinkedRefund(it, keys) }.sumOf { it.moneyIn }

    /** Money-out transactions that [refund] could belong to, best guess first. */
    fun refundCandidates(refund: Txn): List<Txn> {
        val refunds = refundTotals()
        val refDate = java.time.LocalDate.parse(refund.date)
        val payee = refund.merchant.trim().lowercase()
        return txns.filter {
            !it.isIncome && it.date <= refund.date &&
                java.time.LocalDate.parse(it.date) >= refDate.minusDays(120) &&
                netOut(it, refunds) + (if (refund.refundOf == it.key) refund.moneyIn else 0.0) >= refund.moneyIn - 0.005
        }.sortedWith(
            compareBy<Txn>(
                { kotlin.math.abs(it.moneyOut - refund.moneyIn) > 0.005 },      // same amount first
                { it.merchant.trim().lowercase() != payee },                     // then same payee
                { -java.time.LocalDate.parse(it.date).toEpochDay() },           // then most recent
            )
        )
    }

    /**
     * Links an unlinked refund automatically when there's an obvious match:
     * a purchase with exactly the same amount, or a bigger one from the same payee.
     */
    private fun autoLink(refund: Txn): Boolean {
        val payee = refund.merchant.trim().lowercase()
        val best = refundCandidates(refund).firstOrNull {
            kotlin.math.abs(it.moneyOut - refund.moneyIn) < 0.005 || it.merchant.trim().lowercase() == payee
        } ?: return false
        replace(refund.key) { it.copy(refundOf = best.key) }
        return true
    }

    private fun autoLinkAll() {
        txns.filter { it.isIncome && it.category == REFUND && it.refundOf == null }
            .forEach { r -> txns.firstOrNull { it.key == r.key }?.let { autoLink(it) } }
    }

    /** Sets what [refundKey] refunds; [outKey] null = don't link (count it as money in). */
    fun linkRefund(refundKey: String, outKey: String?) {
        replace(refundKey) { it.copy(refundOf = outKey ?: "") }
        save()
    }

    private fun replace(key: String, f: (Txn) -> Txn) {
        val i = txns.indexOfFirst { it.key == key }
        if (i >= 0) txns[i] = f(txns[i])
    }

    /** Balance after the last transaction of the month, from the bank's own balance column. */
    fun moneyLeft(month: String): Double? =
        inMonth(month).lastOrNull { !it.balance.isNaN() }?.balance

    // ------------------------------------------------------------------ import

    fun import(uri: Uri) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            val result = try {
                val rows = withContext(Dispatchers.IO) {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() } ?: error("Couldn't open the file")
                    CimbStatement.parse(bytes)
                }
                val existing = txns.map { it.key }.toHashSet()
                var seq = (txns.maxOfOrNull { it.seq } ?: 0L) + 1
                var added = 0
                var skipped = 0
                var need = 0
                for (r in rows) {
                    val key = r.key()
                    if (!existing.add(key)) { skipped++; continue }
                    val cat = Categorizer.categorize(r, learned)
                    if (cat == null) need++
                    txns.add(
                        Txn(key, r.date, r.description, r.merchant, r.moneyOut, r.moneyIn, r.balance, seq++, cat)
                    )
                    added++
                }
                autoLinkAll()
                save()
                ImportResult(added, skipped, need)
            } catch (e: Exception) {
                ImportResult(0, 0, 0, e.message ?: e.toString())
            }
            lastImport = result
            busy = false
        }
    }

    // ------------------------------------------------------------------ added by hand

    /** Adds a money-out by hand, or updates the one with [key]. No balance, so "money left" stays the bank's. */
    fun saveManual(key: String?, date: String, name: String, amount: Double, category: String) {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        if (key == null) {
            txns.add(
                Txn(
                    key = MANUAL_PREFIX + java.util.UUID.randomUUID(),
                    date = date,
                    description = "Added by hand",
                    merchant = clean,
                    moneyOut = amount,
                    moneyIn = 0.0,
                    balance = Double.NaN,
                    seq = (txns.maxOfOrNull { it.seq } ?: 0L) + 1,
                    category = category,
                )
            )
        } else {
            replace(key) { it.copy(date = date, merchant = clean, moneyOut = amount, category = category) }
        }
        save()
    }

    fun deleteManual(key: String) {
        txns.removeAll { it.key == key && it.isManual }
        for (i in txns.indices) if (txns[i].refundOf == key) txns[i] = txns[i].copy(refundOf = null)
        autoLinkAll()
        save()
    }

    // ------------------------------------------------------------------ categories

    /**
     * Sets [txn]'s category. With [remember], the payee is remembered and every other
     * uncategorised transaction from the same payee is filled in too.
     */
    fun setCategory(txn: Txn, category: String, remember: Boolean = true) {
        val mkey = Categorizer.memoryKey(txn.merchant, txn.isIncome)
        if (remember) learned[mkey] = category
        for (i in txns.indices) {
            val t = txns[i]
            val samePayee = Categorizer.memoryKey(t.merchant, t.isIncome) == mkey
            if (t.key == txn.key || (remember && samePayee && t.category == null)) {
                txns[i] = t.copy(category = category, refundOf = if (category == t.category) t.refundOf else null)
            }
        }
        autoLinkAll()
        save()
    }

    /** Transactions that belong to a remembered payee rule. */
    fun payeeCount(memoryKey: String): Int =
        txns.count { Categorizer.memoryKey(it.merchant, it.isIncome) == memoryKey }

    /**
     * Changes a remembered payee's category and re-categorises every transaction
     * from that payee, old ones included. Returns how many transactions changed.
     */
    fun changeRemembered(memoryKey: String, category: String): Int {
        learned[memoryKey] = category
        var changed = 0
        for (i in txns.indices) {
            val t = txns[i]
            if (Categorizer.memoryKey(t.merchant, t.isIncome) == memoryKey && t.category != category) {
                txns[i] = t.copy(category = category, refundOf = null)
                changed++
            }
        }
        autoLinkAll()
        save()
        return changed
    }

    fun forget(memoryKey: String) {
        learned.remove(memoryKey)
        save()
    }

    /** Adds a category. Returns an error message, or null when it worked. */
    fun addCategory(rawName: String, income: Boolean, color: Int): String? {
        val name = rawName.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) return "Type a name"
        if (name == NEEDS_CATEGORY) return "That name is reserved"
        if (categoriesFor(income).any { it.equals(name, ignoreCase = true) }) return "\"$name\" already exists"
        (if (income) customIncome else customSpending).add(name)
        CategoryColors.set(name, color)
        save()
        return null
    }

    /** Renames a custom category everywhere and/or changes its colour. Returns an error message or null. */
    fun editCategory(old: String, income: Boolean, rawName: String, color: Int): String? {
        val name = rawName.trim().replace(Regex("\\s+"), " ")
        val list = if (income) customIncome else customSpending
        if (name != old) {
            if (old !in list) return "Built-in categories can't be renamed"
            if (name.isEmpty()) return "Type a name"
            if (name == NEEDS_CATEGORY) return "That name is reserved"
            if (categoriesFor(income).any { it != old && it.equals(name, ignoreCase = true) }) return "\"$name\" already exists"
            list[list.indexOf(old)] = name
            for (i in txns.indices) {
                val t = txns[i]
                if (t.isIncome == income && t.category == old) txns[i] = t.copy(category = name)
            }
            val prefix = if (income) "in:" else "out:"
            learned.entries.filter { it.key.startsWith(prefix) && it.value == old }.map { it.key }
                .forEach { learned[it] = name }
            // keep the old colour entry if the other side still uses that name
            if (old !in categoriesFor(!income)) CategoryColors.remove(old)
        }
        CategoryColors.set(name, color)
        save()
        return null
    }

    /** Deletes a custom category. Its transactions go back to "needs category". */
    fun deleteCategory(name: String, income: Boolean) {
        val list = if (income) customIncome else customSpending
        if (!list.remove(name)) return
        for (i in txns.indices) {
            val t = txns[i]
            if (t.isIncome == income && t.category == name) txns[i] = t.copy(category = null)
        }
        val prefix = if (income) "in:" else "out:"
        learned.entries.filter { it.key.startsWith(prefix) && it.value == name }.map { it.key }
            .forEach { learned.remove(it) }
        if (name !in categoriesFor(!income)) CategoryColors.remove(name)
        save()
    }

    fun usageCount(name: String, income: Boolean): Int = txns.count { it.isIncome == income && it.category == name }

    fun deleteMonth(month: String) {
        txns.removeAll { it.month == month }
        val keys = byKey()
        for (i in txns.indices) {
            val o = txns[i].refundOf
            if (!o.isNullOrEmpty() && o !in keys) txns[i] = txns[i].copy(refundOf = null)
        }
        save()
    }

    fun deleteAll() {
        txns.clear()
        save()
    }

    // ------------------------------------------------------------------ storage

    private fun load() {
        learned.putAll(SEED_RULES)
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText())
            root.optJSONObject("learned")?.let { l ->
                learned.clear()
                l.keys().forEach { k -> learned[k] = l.getString(k) }
            }
            root.optJSONArray("customSpending")?.let { a -> for (i in 0 until a.length()) customSpending.add(a.getString(i)) }
            root.optJSONArray("customIncome")?.let { a -> for (i in 0 until a.length()) customIncome.add(a.getString(i)) }
            root.optJSONObject("colors")?.let { c -> c.keys().forEach { k -> CategoryColors.set(k, c.getInt(k)) } }
            val arr = root.optJSONArray("txns") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                txns.add(
                    Txn(
                        key = o.getString("key"),
                        date = o.getString("date"),
                        description = o.getString("desc"),
                        merchant = o.getString("merchant"),
                        moneyOut = o.getDouble("out"),
                        moneyIn = o.getDouble("in"),
                        balance = if (o.isNull("bal")) Double.NaN else o.getDouble("bal"),
                        seq = o.getLong("seq"),
                        category = if (o.isNull("cat")) null else o.getString("cat"),
                        refundOf = if (o.isNull("refundOf") || !o.has("refundOf")) null else o.getString("refundOf"),
                    )
                )
            }
        } catch (_: Exception) {
            // corrupt file: keep the backup, start fresh
            file.copyTo(File(file.parentFile, "money.broken.json"), overwrite = true)
        }
    }

    private fun save() {
        val arr = JSONArray()
        for (t in txns) {
            arr.put(
                JSONObject()
                    .put("key", t.key)
                    .put("date", t.date)
                    .put("desc", t.description)
                    .put("merchant", t.merchant)
                    .put("out", t.moneyOut)
                    .put("in", t.moneyIn)
                    .put("bal", if (t.balance.isNaN()) JSONObject.NULL else t.balance)
                    .put("seq", t.seq)
                    .put("cat", t.category ?: JSONObject.NULL)
                    .put("refundOf", t.refundOf ?: JSONObject.NULL)
            )
        }
        val l = JSONObject()
        learned.forEach { (k, v) -> l.put(k, v) }
        val colors = JSONObject()
        CategoryColors.custom.forEach { (k, v) -> colors.put(k, v) }
        val text = JSONObject()
            .put("txns", arr)
            .put("learned", l)
            .put("customSpending", JSONArray(customSpending.toList()))
            .put("customIncome", JSONArray(customIncome.toList()))
            .put("colors", colors)
            .toString()
        val tmp = File(file.parentFile, "money.json.tmp")
        tmp.writeText(text)
        tmp.renameTo(file)
    }
}
