package com.akumaru.moneytracker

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akumaru.moneytracker.core.Categorizer
import java.time.LocalDate
import java.time.YearMonth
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
    val needCount = vm.uncategorized().size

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
    ) { pad ->
        val m = month
        if (m == null) {
            EmptyState(Modifier.padding(pad)) {
                picker.launch(arrayOf("application/vnd.ms-excel", "application/octet-stream", "*/*"))
            }
        } else {
            val list = vm.inMonth(m)
            val spending = list.filter { !it.isIncome }
            val spent = spending.sumOf { it.moneyOut }
            val received = list.filter { it.isIncome }.sumOf { it.moneyIn }
            val byCat = spending.groupBy { it.category ?: NEEDS_CATEGORY }
                .mapValues { e -> e.value.sumOf { it.moneyOut } }
                .toList().sortedByDescending { it.second }
            val incomeByCat = list.filter { it.isIncome }.groupBy { it.category ?: NEEDS_CATEGORY }
                .mapValues { e -> e.value.sumOf { it.moneyIn } }
                .toList().sortedByDescending { it.second }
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
                    MonthlyBars(
                        "Spending per month", months, m, MaterialTheme.colorScheme.primary,
                        value = { mo -> vm.inMonth(mo).filter { !it.isIncome }.sumOf { it.moneyOut } },
                    ) { month = it; filter = null }
                }
                item {
                    MonthlyBars(
                        "Income per month", months, m, incomeColor(),
                        value = { mo -> vm.inMonth(mo).filter { it.isIncome }.sumOf { it.moneyIn } },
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
                        Stat("Spent", rm(spent), Modifier.weight(1f))
                        Stat("Received", rm(received), Modifier.weight(1f))
                        Stat("Money left", vm.moneyLeft(m)?.let { rm(it) } ?: "–", Modifier.weight(1f), bold = true)
                    }
                }

                if (byCat.isNotEmpty()) item {
                    Card {
                        Column(Modifier.padding(16.dp)) {
                            Text("Spending by category", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Donut(byCat, spent, "Spent", Modifier.fillMaxWidth().height(180.dp))
                            Spacer(Modifier.height(12.dp))
                            byCat.forEach { (cat, amt) ->
                                val f = "out:$cat"
                                CategoryLine(
                                    cat, amt, if (spent > 0) amt / spent else 0.0,
                                    selected = filter == f,
                                ) { filter = if (filter == f) null else f }
                            }
                            if (filter?.startsWith("out:") == true) {
                                TextButton(onClick = { filter = null }) { Text("Show all transactions") }
                            }
                        }
                    }
                }

                if (incomeByCat.isNotEmpty()) item {
                    Card {
                        Column(Modifier.padding(16.dp)) {
                            Text("Income by category", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Donut(incomeByCat, received, "Received", Modifier.fillMaxWidth().height(180.dp))
                            Spacer(Modifier.height(12.dp))
                            incomeByCat.forEach { (cat, amt) ->
                                val f = "in:$cat"
                                CategoryLine(
                                    cat, amt, if (received > 0) amt / received else 0.0,
                                    selected = filter == f,
                                ) { filter = if (filter == f) null else f }
                            }
                            if (filter?.startsWith("in:") == true) {
                                TextButton(onClick = { filter = null }) { Text("Show all transactions") }
                            }
                        }
                    }
                }

                item {
                    Text(
                        if (filter == null) "Transactions (${shown.size})"
                        else (if (filter!!.startsWith("in:")) "Income · " else "Spending · ") +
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
                    item(key = t.key) { TxnRow(t) { editing = t } }
                }
                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }

    editing?.let { t ->
        CategoryDialog(vm, t, onDismiss = { editing = null }) { cat, keep ->
            vm.setCategory(t, cat, keep)
            editing = null
        }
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
            text = { Text("Transactions are removed from the app. Remembered categories are kept. You can import the CIMB file again.") },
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
private fun incomeColor(): Color =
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
private fun TxnRow(t: Txn, onClick: () -> Unit) {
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
        }
        Text(
            (if (t.isIncome) "+ " else "− ") + rm(t.amount),
            color = if (t.isIncome) Color(0xFF1A8F5A) else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CategoryDialog(vm: MoneyViewModel, t: Txn, onDismiss: () -> Unit, onPick: (String, Boolean) -> Unit) {
    var keep by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    val options = vm.categoriesFor(t.isIncome)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.merchant, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Text("${dayLabel(t.date)} · ${rm(t.amount)}", color = MaterialTheme.colorScheme.outline)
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
            title = if (t.isIncome) "New income category" else "New spending category",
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

// ---------------------------------------------------------------- one-tap sorting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorizeScreen(vm: MoneyViewModel, onDone: () -> Unit) {
    val skipped = remember { mutableStateListOf<String>() }
    val queue = vm.uncategorized().filter { it.key !in skipped }
    val total = remember { vm.uncategorized().size.coerceAtLeast(1) }
    val current = queue.firstOrNull()
    var adding by remember { mutableStateOf(false) }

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
                        (if (current.isIncome) "Received " else "Spent ") + rm(current.amount),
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
                    CategoryButton(c, selected = false) { vm.setCategory(current, c, remember = true) }
                }
                item { NewCategoryButton { adding = true } }
            }
            if (adding) {
                CategoryEditor(
                    title = if (current.isIncome) "New income category" else "New spending category",
                    initialName = "", initialColor = PICKER_COLORS[0], nameEditable = true,
                    onDismiss = { adding = false },
                    onSave = { name, color ->
                        vm.addCategory(name, current.isIncome, color).also { err ->
                            if (err == null) {
                                adding = false
                                vm.setCategory(current, name.trim().replace(Regex("\\s+"), " "), remember = true)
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
                    "Payees the app learned from you. Built-in rules (Shopee, Setel, Cyberport parking…) aren't listed. " +
                        "Delete one to be asked again next time.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(12.dp))
            }
            if (rules.isEmpty()) item { Text("Nothing remembered yet.") }
            items(rules, key = { it.first }) { (k, cat) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(k.substringAfter(':').uppercase(Locale.ROOT), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (k.startsWith("in:")) "Money in → " else "Money out → ") + cat,
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    FilledTonalButton(onClick = { vm.forget(k) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Forget", modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider()
            }
        }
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
                        Text(if (income) "Income" else "Spending", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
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
                isNew -> if (income) "New income category" else "New spending category"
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
