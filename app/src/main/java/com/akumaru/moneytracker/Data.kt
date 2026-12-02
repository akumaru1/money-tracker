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
) {
    val isIncome: Boolean get() = moneyIn > 0 && moneyOut == 0.0
    val month: String get() = date.substring(0, 7)
    val amount: Double get() = if (isIncome) moneyIn else moneyOut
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
    var lastImport by mutableStateOf<ImportResult?>(null)
    var busy by mutableStateOf(false)

    init { load() }

    // ------------------------------------------------------------------ queries

    fun months(): List<String> = txns.map { it.month }.distinct().sorted()

    fun inMonth(month: String): List<Txn> =
        txns.filter { it.month == month }.sortedWith(compareBy<Txn>({ it.date }, { it.seq }))

    fun uncategorized(): List<Txn> =
        txns.filter { it.category == null }.sortedWith(compareBy<Txn>({ it.date }, { it.seq }))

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
                save()
                ImportResult(added, skipped, need)
            } catch (e: Exception) {
                ImportResult(0, 0, 0, e.message ?: e.toString())
            }
            lastImport = result
            busy = false
        }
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
                txns[i] = t.copy(category = category)
            }
        }
        save()
    }

    fun forget(memoryKey: String) {
        learned.remove(memoryKey)
        save()
    }

    fun deleteMonth(month: String) {
        txns.removeAll { it.month == month }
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
            )
        }
        val l = JSONObject()
        learned.forEach { (k, v) -> l.put(k, v) }
        val text = JSONObject().put("txns", arr).put("learned", l).toString()
        val tmp = File(file.parentFile, "money.json.tmp")
        tmp.writeText(text)
        tmp.renameTo(file)
    }
}
