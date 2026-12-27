package com.akumaru.moneytracker

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akumaru.moneytracker.core.Categorizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------- helpers

private val PALETTE = listOf(
    Color(0xFF2A78D6), Color(0xFFE8692F), Color(0xFF1AAE7A), Color(0xFF8E44AD), Color(0xFFD64F7F),
    Color(0xFF0F3C6E), Color(0xFF128A0E), Color(0xFFC9A227), Color(0xFF5D6D7E), Color(0xFF17A2B8),
    Color(0xFFB03A2E), Color(0xFF6C5CE7), Color(0xFF7F8C8D), Color(0xFF2ECC71), Color(0xFFE67E22),
    Color(0xFF34495E), Color(0xFFAF7AC5), Color(0xFF45B39D), Color(0xFF95A5A6),
)

/** Colours offered when creating a category or changing its colour. */
val PICKER_COLORS = listOf(
    0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF5E35B1, 0xFF3949AB, 0xFF1E88E5,
    0xFF039BE5, 0xFF00ACC1, 0xFF00897B, 0xFF43A047, 0xFF7CB342, 0xFFC0CA33,
    0xFFFDD835, 0xFFFFB300, 0xFFFB8C00, 0xFFF4511E, 0xFF6D4C41, 0xFF757575,
    0xFF546E7A, 0xFF0F3C6E, 0xFF1B5E20, 0xFFAD1457, 0xFF4A148C, 0xFF00695C,
).map { it.toInt() }

fun categoryColor(cat: String?): Color {
    if (cat == null || cat == NEEDS_CATEGORY) return Color(0xFF9E9E9E)
    CategoryColors.custom[cat]?.let { return Color(it) }
    val i = Categorizer.SPENDING.indexOf(cat).takeIf { it >= 0 }
        ?: (Categorizer.INCOME.indexOf(cat) + 7).takeIf { it >= 7 }
        ?: (cat.hashCode() and 0x7fffffff)
    return PALETTE[i % PALETTE.size]
}

fun rm(v: Double): String = "RM " + String.format(Locale.US, "%,.2f", v)

/** Small line under a transaction that's part of a refund pair. */
fun refundNote(t: Txn, keys: Map<String, Txn>, refunds: Map<String, Double>): String? {
    if (t.isIncome && t.category == REFUND) {
        val o = t.refundOf
        return if (!o.isNullOrEmpty() && o in keys) "Refund of ${keys[o]!!.merchant} (${shortDay(keys[o]!!.date)}), not counted as money in"
        else "Not linked to a purchase – tap to link"
    }
    val back = refunds[t.key] ?: return null
    return if (back >= t.moneyOut - 0.005) "Fully refunded, not counted as money out" else "${rm(back)} refunded, counts as ${rm(t.moneyOut - back)}"
}

fun shortDay(d: String): String = LocalDate.parse(d).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))

fun monthLabel(m: String): String =
    YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

fun shortMonth(m: String): String =
    YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH))

fun dayLabel(d: String): String =
    LocalDate.parse(d).format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))

// ---------------------------------------------------------------- home

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MoneyViewModel, onCategorize: () -> Unit, onRules: () -> Unit, onCategories: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import(uri)
    }
    val months = vm.months()
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    if (month == null || month !in months) month = months.lastOrNull()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) } // "month" | "all"
    var showIn by rememberSaveable { mutableStateOf(false) }   // charts: money in or money out
    var linking by remember { mutableStateOf<String?>(null) }  // key of a refund to link
    var manual by rememberSaveable { mutableStateOf<String?>(null) }  // hand-added form: "" = new, else key to edit
    val needCount = vm.uncategorized().size

    val manualKey = manual
    if (manualKey != null) {
        ManualScreen(vm, vm.byKey()[manualKey], onBack = { manual = null }) { savedMonth ->
            month = savedMonth
            filter = null
            manual = null
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Money Tracker") },
                actions = {
                    IconButton(onClick = { picker.launch(arrayOf("application/vnd.ms-excel", "application/octet-stream", "*/*")) }) {
                        Icon(Icons.Filled.Add, contentDescription = "Import CIMB file")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Categories & colours") }, onClick = { menu = false; onCategories() })
                            DropdownMenuItem(text = { Text("Remembered categories") }, onClick = { menu = false; onRules() })
                            if (month != null) DropdownMenuItem(text = { Text("Delete this month") }, onClick = { menu = false; confirm = "month" })
                            DropdownMenuItem(text = { Text("Delete all data") }, onClick = { menu = false; confirm = "all" })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { manual = "" },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Money out") },
            )
        },
    ) { pad ->
        val m = month
        if (m == null) {
            EmptyState(Modifier.padding(pad)) {
                picker.launch(arrayOf("application/vnd.ms-excel", "application/octet-stream", "*/*"))
            }
        } else {
            val list = vm.inMonth(m)
            val keys = vm.byKey()
            val refunds = vm.refundTotals()
            val outTotal = vm.totalOut(m, refunds)
            val inTotal = vm.totalIn(m, keys)
            // donut follows the In/Out switch; refunds are cancelled against their purchase
            val byCat = if (showIn) {
                list.filter { it.isIncome && !vm.isLinkedRefund(it, keys) }
                    .groupBy { it.category ?: NEEDS_CATEGORY }
                    .mapValues { e -> e.value.sumOf { it.moneyIn } }
            } else {
                list.filter { !it.isIncome }
                    .groupBy { it.category ?: NEEDS_CATEGORY }
                    .mapValues { e -> e.value.sumOf { vm.netOut(it, refunds) } }
            }.filterValues { it > 0.005 }.toList().sortedByDescending { it.second }
            val donutTotal = if (showIn) inTotal else outTotal
            // filter is "out:<cat>" or "in:<cat>" so a name used on both sides (Family) stays separate
            val shown = if (filter == null) list else list.filter {
                (if (it.isIncome) "in:" else "out:") + (it.category ?: NEEDS_CATEGORY) == filter
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (vm.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

                if (needCount > 0) item {
                    Card(
                        onClick = onCategorize,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$needCount transaction${if (needCount == 1) "" else "s"} need a category",
                                Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                            )
                            Text("Sort now ›", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showIn,
                            onClick = { showIn = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Money out") }
                        SegmentedButton(
                            selected = showIn,
                            onClick = { showIn = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Money in") }
                    }
                }

                item {
                    MonthlyBars(
                        if (showIn) "Money in per month" else "Money out per month",
                        months, m,
                        if (showIn) inColor() else MaterialTheme.colorScheme.primary,
                        value = { mo -> if (showIn) vm.totalIn(mo, keys) else vm.totalOut(mo, refunds) },
                    ) { month = it; filter = null }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val i = months.indexOf(m)
                        TextButton(enabled = i > 0, onClick = { month = months[i - 1]; filter = null }) { Text("‹", fontSize = 24.sp) }
                        Text(monthLabel(m), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                        TextButton(enabled = i < months.size - 1, onClick = { month = months[i + 1]; filter = null }) { Text("›", fontSize = 24.sp) }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("Money out", rm(outTotal), Modifier.weight(1f))
                        Stat("Money in", rm(inTotal), Modifier.weight(1f))
                        Stat("Money left", vm.moneyLeft(m)?.let { rm(it) } ?: "–", Modifier.weight(1f), bold = true)
                    }
                }

                if (byCat.isNotEmpty()) item {
                    val side = if (showIn) "in:" else "out:"
                    Card {
                        Column(Modifier.padding(16.dp)) {
                            Text(if (showIn) "Money in by category" else "Money out by category", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Donut(byCat, donutTotal, if (showIn) "In" else "Out", Modifier.fillMaxWidth().height(180.dp))
                            Spacer(Modifier.height(12.dp))
                            byCat.forEach { (cat, amt) ->
                                val f = side + cat
                                CategoryLine(
                                    cat, amt, if (donutTotal > 0) amt / donutTotal else 0.0,
                                    selected = filter == f,
                                ) { filter = if (filter == f) null else f }
                            }
                            if (!showIn && refunds.isNotEmpty() && list.any { refunds.containsKey(it.key) }) {
                                Text(
                                    "Refunded purchases are counted minus what came back.",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                }

                if (filter != null) item {
                    TextButton(onClick = { filter = null }) { Text("Show all transactions") }
                }

                item {
                    Text(
                        if (filter == null) "Transactions (${shown.size})"
                        else (if (filter!!.startsWith("in:")) "Money in · " else "Money out · ") +
                            "${filter!!.substringAfter(':')} (${shown.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                var lastDate = ""
                shown.asReversed().forEach { t ->
                    if (t.date != lastDate) {
                        lastDate = t.date
                        item(key = "d-${t.date}") {
                            Text(dayLabel(t.date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    item(key = t.key) { TxnRow(t, listOfNotNull(if (t.isManual) "Added by hand" else null, refundNote(t, keys, refunds)).joinToString(" · ").ifEmpty { null }) {
                        if (t.isManual) manual = t.key else editing = t
                    } }
                }
                item { Spacer(Modifier.height(88.dp)) }  // room for the Money out button
            }
        }
    }

    editing?.let { t ->
        CategoryDialog(
            vm, t,
            onDismiss = { editing = null },
            onLink = { editing = null; linking = t.key },
        ) { cat, keep ->
            vm.setCategory(t, cat, keep)
            editing = null
            if (cat == REFUND && t.isIncome && vm.byKey()[t.key]?.refundOf == null) linking = t.key
        }
    }

    linking?.let { k ->
        vm.byKey()[k]?.let { r -> RefundPicker(vm, r) { linking = null } } ?: run { linking = null }
    }

    vm.lastImport?.let { r ->
        AlertDialog(
            onDismissRequest = { vm.lastImport = null },
            title = { Text(if (r.error != null) "Couldn't import" else "Imported") },
            text = {
                if (r.error != null) Text(r.error)
                else Text(
                    buildString {
                        append("${r.added} new transaction${if (r.added == 1) "" else "s"} added.")
                        if (r.skipped > 0) append("\n${r.skipped} already in the app, skipped.")
                        if (r.needCategory > 0) append("\n${r.needCategory} need a category.")
                    }
                )
            },
            confirmButton = {
                if (r.error == null && vm.uncategorized().isNotEmpty()) {
                    Button(onClick = { vm.lastImport = null; onCategorize() }) { Text("Sort now") }
                } else {
                    TextButton(onClick = { vm.lastImport = null }) { Text("OK") }
                }
            },
            dismissButton = {
                if (r.error == null && vm.uncategorized().isNotEmpty()) {
                    TextButton(onClick = { vm.lastImport = null }) { Text("Later") }
                }
            },
        )
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (what == "all") "Delete all data?" else "Delete ${month?.let { monthLabel(it) }}?") },
            text = {
                val byHand = vm.txns.count { it.isManual && (what == "all" || it.month == month) }
                Text(
                    "Transactions are removed from the app. Remembered categories are kept. You can import the CIMB file again." +
                        if (byHand > 0) "\n\n$byHand added by hand will be gone for good: they aren't in the CIMB file." else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "all") vm.deleteAll() else month?.let { vm.deleteMonth(it) }
                    confirm = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onImport: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No transactions yet", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "Download your transaction history (.xls) from CIMB Clicks, then import it here. " +
                "Importing the same file or an overlapping one again is safe: transactions already in the app are skipped.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onImport) { Text("Import CIMB .xls") }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, bold: Boolean = false) {
    Card(modifier) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                fontSize = 15.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun inColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFF8AB4F8) else Color(0xFF1E5AA8)

@Composable
private fun MonthlyBars(
    title: String,
    months: List<String>,
    selected: String,
    color: Color,
    value: (String) -> Double,
    onPick: (String) -> Unit,
) {
    val totals = months.map { m -> m to value(m) }
    val max = totals.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    val state = rememberLazyListState()
    LaunchedEffect(months.size) { if (months.isNotEmpty()) state.scrollToItem(months.size - 1) }
    val itemW = 64.dp
    val gap = 10.dp

    @Composable
    fun Bar(m: String, total: Double, modifier: Modifier) {
        val sel = m == selected
        Column(
            modifier.clip(RoundedCornerShape(8.dp)).clickable { onPick(m) }.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                String.format(Locale.US, "%,.0f", total),
                fontSize = 11.sp,
                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
            )
            Box(Modifier.height(100.dp).width(28.dp), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight((total / max).toFloat().coerceIn(0.02f, 1f))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (sel) color else color.copy(alpha = 0.35f))
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(shortMonth(m), fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val needed = itemW * totals.size + gap * (totals.size - 1).coerceAtLeast(0)
                if (needed <= maxWidth) {
                    // few months: spread the bars over the whole card
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        totals.forEach { (m, total) -> Bar(m, total, Modifier.weight(1f)) }
                    }
                } else {
                    // many months: scroll sideways, newest month shown first
                    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(gap)) {
                        items(totals) { (m, total) -> Bar(m, total, Modifier.width(itemW)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Donut(parts: List<Pair<String, Double>>, total: Double, label: String, modifier: Modifier) {
    val ring = MaterialTheme.colorScheme.surface
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(170.dp)) {
            val strokeW = size.minDimension * 0.22f
            val d = size.minDimension - strokeW
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            var start = -90f
            for ((cat, amt) in parts) {
                val sweep = if (total > 0) (amt / total * 360.0).toFloat() else 0f
                drawArc(categoryColor(cat), start, sweep, false, topLeft, Size(d, d), style = Stroke(strokeW))
                if (parts.size > 1) drawArc(ring, start + sweep - 0.6f, 0.6f, false, topLeft, Size(d, d), style = Stroke(strokeW))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Text(rm(total), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CategoryLine(cat: String, amount: Double, share: Double, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(cat)))
        Spacer(Modifier.width(10.dp))
        Text(cat, Modifier.weight(1f))
        Text(String.format(Locale.US, "%.1f%%", share * 100), color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
        Spacer(Modifier.width(12.dp))
        Text(rm(amount), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TxnRow(t: Txn, note: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(t.category)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(t.merchant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                t.category ?: "Needs category – tap to set",
                fontSize = 12.sp,
                color = if (t.category == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
            )
            if (note != null) Text(note, fontSize = 11.sp, color = inColor(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(
            (if (t.isIncome) "+ " else "− ") + rm(t.amount),
            color = if (t.isIncome) Color(0xFF1A8F5A) else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CategoryDialog(
    vm: MoneyViewModel,
    t: Txn,
    onDismiss: () -> Unit,
    onLink: () -> Unit,
    onPick: (String, Boolean) -> Unit,
) {
    var keep by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    val options = vm.categoriesFor(t.isIncome)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.merchant, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Text("${dayLabel(t.date)} · ${rm(t.amount)}", color = MaterialTheme.colorScheme.outline)
                if (t.isIncome && t.category == REFUND) {
                    val orig = t.refundOf?.takeIf { it.isNotEmpty() }?.let { vm.byKey()[it] }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            orig?.let { "Refund of ${it.merchant} · ${rm(it.moneyOut)}" } ?: "Not linked to a purchase",
                            Modifier.weight(1f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = onLink) { Text(if (orig == null) "Link" else "Change") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keep, onCheckedChange = { keep = it })
                    Text("Remember for this payee", fontSize = 14.sp)
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(320.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(options) { c ->
                        CategoryButton(c, selected = c == t.category) { onPick(c, keep) }
                    }
                    item { NewCategoryButton { adding = true } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (adding) {
        CategoryEditor(
            title = if (t.isIncome) "New money in category" else "New money out category",
            initialName = "", initialColor = PICKER_COLORS[0], nameEditable = true,
            onDismiss = { adding = false },
            onSave = { name, color ->
                vm.addCategory(name, t.isIncome, color).also { err ->
                    if (err == null) { adding = false; onPick(name.trim().replace(Regex("\\s+"), " "), keep) }
                }
            },
        )
    }
}

@Composable
private fun NewCategoryButton(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("New category", fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * Name + colour form. [onSave] returns an error message to show, or null to close.
 */
@Composable
fun CategoryEditor(
    title: String,
    initialName: String,
    initialColor: Int,
    nameEditable: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> String?,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Name") },
                    singleLine = true,
                    enabled = nameEditable,
                    isError = error != null,
                    supportingText = {
                        when {
                            error != null -> Text(error!!)
                            !nameEditable -> Text("Built-in category: only the colour can change")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier.height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(PICKER_COLORS) { c ->
                        val sel = c == color
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (sel) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(Color(color)))
                    Spacer(Modifier.width(8.dp))
                    Text(name.ifBlank { "Preview" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { error = onSave(name, color) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun CategoryButton(c: String, selected: Boolean, onClick: () -> Unit) {
    val bg = categoryColor(c)
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) bg else bg.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            c,
            textAlign = TextAlign.Center,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )
    }
}

// ---------------------------------------------------------------- money out added by hand

private val AMOUNT_INPUT = Regex("\\d{0,7}(\\.\\d{0,2})?")

/** Form for a money-out typed in by hand. [existing] null = new. [onSaved] gets the month it landed in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualScreen(vm: MoneyViewModel, existing: Txn?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.moneyOut) } ?: "") }
    var name by rememberSaveable { mutableStateOf(existing?.merchant ?: "") }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now().toString()) }
    var category by rememberSaveable { mutableStateOf(existing?.category) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val value = amount.toDoubleOrNull() ?: 0.0
    val ready = value > 0 && name.isNotBlank() && category != null
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add money out" else "Edit money out") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (existing != null) IconButton(onClick = { deleting = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                    TextButton(
                        enabled = ready,
                        onClick = {
                            vm.saveManual(existing?.key, date, name, value, category!!)
                            onSaved(date.substring(0, 7))
                        },
                    ) { Text("Save") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> v.replace(',', '.').let { if (AMOUNT_INPUT.matches(it)) amount = it } },
                label = { Text("Amount") },
                prefix = { Text("RM ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    (if (date == LocalDate.now().toString()) "Today, " else "") +
                        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH))
                )
            }
            Text("Category", style = MaterialTheme.typography.titleMedium)
            // null = the "New category" button at the end
            (vm.spendingCategories() + listOf<String?>(null)).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { c ->
                        Box(Modifier.weight(1f)) {
                            if (c == null) NewCategoryButton { adding = true }
                            else CategoryButton(c, selected = c == category) { category = c }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }

    if (picking) {
        // the picker works in UTC midnights
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(LocalDate.now())
                override fun isSelectableYear(year: Int): Boolean = year <= LocalDate.now().year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }

    if (adding) {
        CategoryEditor(
            title = "New money out category",
            initialName = "", initialColor = PICKER_COLORS[0], nameEditable = true,
            onDismiss = { adding = false },
            onSave = { n, color ->
                vm.addCategory(n, false, color).also { err ->
                    if (err == null) { adding = false; category = n.trim().replace(Regex("\\s+"), " ") }
                }
            },
        )
    }

    if (deleting && existing != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete this money out?") },
            text = { Text("${existing.merchant} · ${rm(existing.moneyOut)}") },
            confirmButton = {
                TextButton(onClick = { vm.deleteManual(existing.key); onBack() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- one-tap sorting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorizeScreen(vm: MoneyViewModel, onDone: () -> Unit) {
    val skipped = remember { mutableStateListOf<String>() }
    val queue = vm.uncategorized().filter { it.key !in skipped }
    val total = remember { vm.uncategorized().size.coerceAtLeast(1) }
    val current = queue.firstOrNull()
    var adding by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf<String?>(null) }
    fun pick(t: Txn, c: String) {
        vm.setCategory(t, c, remember = true)
        if (c == REFUND && t.isIncome && vm.byKey()[t.key]?.refundOf == null) linking = t.key
    }
    linking?.let { k ->
        vm.byKey()[k]?.let { r -> RefundPicker(vm, r) { linking = null } } ?: run { linking = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sort transactions") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        if (current == null) {
            Column(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (skipped.isEmpty()) "All sorted 🎉" else "Done for now", style = MaterialTheme.typography.headlineSmall)
                if (skipped.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("${skipped.size} skipped. They stay marked so you can sort them later.", textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(24.dp))
                Button(onClick = onDone) { Text("Back to summary") }
            }
            return@Scaffold
        }

        val options = vm.categoriesFor(current.isIncome)
        val done = total - vm.uncategorized().size
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            LinearProgressIndicator(
                progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text("${queue.size} left", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        (if (current.isIncome) "Money in " else "Money out ") + rm(current.amount),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (current.isIncome) Color(0xFF1A8F5A) else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(current.merchant, style = MaterialTheme.typography.titleMedium)
                    Text(dayLabel(current.date), color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(current.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Tap where it goes. Other payments to the same payee are sorted too.", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(options) { c ->
                    CategoryButton(c, selected = false) { pick(current, c) }
                }
                item { NewCategoryButton { adding = true } }
            }
            if (adding) {
                CategoryEditor(
                    title = if (current.isIncome) "New money in category" else "New money out category",
                    initialName = "", initialColor = PICKER_COLORS[0], nameEditable = true,
                    onDismiss = { adding = false },
                    onSave = { name, color ->
                        vm.addCategory(name, current.isIncome, color).also { err ->
                            if (err == null) {
                                adding = false
                                pick(current, name.trim().replace(Regex("\\s+"), " "))
                            }
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { skipped.add(current.key) }, modifier = Modifier.fillMaxWidth()) {
                Text("Skip for now")
            }
        }
    }
}

// ---------------------------------------------------------------- remembered categories

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(vm: MoneyViewModel, onBack: () -> Unit) {
    val rules = vm.learned.entries.map { it.key to it.value }.sortedBy { it.first.substringAfter(':') }
    var editing by remember { mutableStateOf<String?>(null) }   // memory key
    var forgetting by remember { mutableStateOf<String?>(null) }
    var coloring by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // category to income
    var done by remember { mutableStateOf<String?>(null) }      // result message
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Remembered categories") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                Text(
                    "Payees the app learned from you. Tap one to change its category: every transaction from that payee " +
                        "changes too, old ones included. Tap the coloured dot to change the category's colour everywhere in the app. " +
                        "Delete one to be asked again next time. " +
                        "Built-in rules (Shopee, Setel, Cyberport parking…) aren't listed.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(12.dp))
            }
            if (rules.isEmpty()) item { Text("Nothing remembered yet.") }
            items(rules, key = { it.first }) { (k, cat) ->
                val n = vm.payeeCount(k)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editing = k }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Change colour of $cat") { coloring = cat to k.startsWith("in:") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(categoryColor(cat)))
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(k.substringAfter(':').uppercase(Locale.ROOT), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (k.startsWith("in:")) "Money in → " else "Money out → ") + cat +
                                " · $n transaction${if (n == 1) "" else "s"}",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    IconButton(onClick = { editing = k }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Change category", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { forgetting = k }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Forget", modifier = Modifier.size(20.dp))
                    }
                }
                HorizontalDivider()
            }
        }
    }

    editing?.let { k ->
        val income = k.startsWith("in:")
        val current = vm.learned[k]
        val n = vm.payeeCount(k)
        var adding by remember(k) { mutableStateOf(false) }
        fun applyCat(cat: String) {
            val changed = vm.changeRemembered(k, cat)
            editing = null
            done = "${k.substringAfter(':').uppercase(Locale.ROOT)} → $cat\n" +
                (if (changed == 0) "No transactions needed changing."
                else "$changed transaction${if (changed == 1) "" else "s"} updated.") +
                (if (cat == REFUND && income) "\nRefunds without an obvious purchase say \"tap to link\" in the list." else "")
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(k.substringAfter(':').uppercase(Locale.ROOT), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    Text(
                        "Pick the new category. All $n transaction${if (n == 1) "" else "s"} from this payee will use it.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.height(320.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(vm.categoriesFor(income)) { c ->
                            CategoryButton(c, selected = c == current) { applyCat(c) }
                        }
                        item { NewCategoryButton { adding = true } }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
            dismissButton = {
                if (current != null) {
                    TextButton(onClick = { editing = null; coloring = current to income }) { Text("Change colour") }
                }
            },
        )
        if (adding) {
            CategoryEditor(
                title = if (income) "New money in category" else "New money out category",
                initialName = "", initialColor = PICKER_COLORS[0], nameEditable = true,
                onDismiss = { adding = false },
                onSave = { name, color ->
                    vm.addCategory(name, income, color).also { err ->
                        if (err == null) { adding = false; applyCat(name.trim().replace(Regex("\\s+"), " ")) }
                    }
                },
            )
        }
    }

    coloring?.let { (cat, income) ->
        CategoryEditor(
            title = "Edit category",
            initialName = cat,
            initialColor = categoryColor(cat).toArgb(),
            nameEditable = vm.isCustom(cat, income),
            onDismiss = { coloring = null },
            onSave = { name, color ->
                vm.editCategory(cat, income, name, color).also { if (it == null) coloring = null }
            },
        )
    }

    forgetting?.let { k ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text("Forget this payee?") },
            text = {
                Text(
                    "${k.substringAfter(':').uppercase(Locale.ROOT)} won't be sorted automatically any more. " +
                        "Transactions already sorted keep their category."
                )
            },
            confirmButton = { TextButton(onClick = { vm.forget(k); forgetting = null }) { Text("Forget") } },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text("Cancel") } },
        )
    }

    done?.let { msg ->
        AlertDialog(
            onDismissRequest = { done = null },
            title = { Text("Updated") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { done = null }) { Text("OK") } },
        )
    }
}

// ---------------------------------------------------------------- categories & colours

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(vm: MoneyViewModel, onBack: () -> Unit) {
    // (name, income) being edited; name "" means a new one
    var editing by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var deleting by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories & colours") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                Text(
                    "Tap a category to change its colour. Categories you made can also be renamed or deleted.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                )
            }
            for (income in listOf(false, true)) {
                item(key = "h-$income") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (income) "Money in" else "Money out", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { editing = "" to income }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
                items(vm.categoriesFor(income), key = { "$income-$it" }) { c ->
                    val custom = vm.isCustom(c, income)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { editing = c to income }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(categoryColor(c)))
                        Spacer(Modifier.width(12.dp))
                        Text(c, Modifier.weight(1f))
                        if (custom) Text("Custom", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    editing?.let { (name, income) ->
        val isNew = name.isEmpty()
        val custom = isNew || vm.isCustom(name, income)
        CategoryEditor(
            title = when {
                isNew -> if (income) "New money in category" else "New money out category"
                else -> "Edit category"
            },
            initialName = name,
            initialColor = if (isNew) PICKER_COLORS[0] else categoryColor(name).toArgb(),
            nameEditable = custom,
            onDismiss = { editing = null },
            onSave = { n, color ->
                (if (isNew) vm.addCategory(n, income, color) else vm.editCategory(name, income, n, color))
                    .also { if (it == null) editing = null }
            },
            onDelete = if (!isNew && custom) ({ editing = null; deleting = name to income }) else null,
        )
    }

    deleting?.let { (name, income) ->
        val used = vm.usageCount(name, income)
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"$name\"?") },
            text = {
                Text(
                    if (used == 0) "No transactions use it."
                    else "$used transaction${if (used == 1) "" else "s"} will go back to \"needs category\" so you can sort them again."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteCategory(name, income); deleting = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- refund linking

/** Lets the user say which purchase a refund gave money back for. */
@Composable
fun RefundPicker(vm: MoneyViewModel, refund: Txn, onDone: () -> Unit) {
    val candidates = remember(refund.key) { vm.refundCandidates(refund).take(40) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Which purchase was refunded?") },
        text = {
            Column {
                Text(
                    "${refund.merchant} gave back ${rm(refund.moneyIn)} on ${shortDay(refund.date)}. " +
                        "Pick the purchase and the refund cancels it out, so neither shows in the charts.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) {
                    Text("No money-out transaction of at least ${rm(refund.moneyIn)} in the 4 months before it.")
                } else {
                    LazyColumn(Modifier.height(320.dp)) {
                        items(candidates, key = { it.key }) { c ->
                            val linked = refund.refundOf == c.key
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (linked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                    .clickable { vm.linkRefund(refund.key, c.key); onDone() }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(c.category)))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.merchant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(shortDay(c.date) + " · " + (c.category ?: NEEDS_CATEGORY), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                                }
                                Text(rm(c.moneyOut), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.linkRefund(refund.key, null); onDone() }) { Text("Don't link") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Later") } },
    )
}
