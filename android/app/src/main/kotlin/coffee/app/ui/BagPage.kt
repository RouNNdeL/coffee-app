package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

// one bag in the kitchen: what's in it, its tag and where it's from. What the coffee is, and its brews, are on the coffee's own pages

/** With more than this in it, in tenths of a gram, marking a bag as empty asks first. */
private const val SURE = 100
private val COLD_INK = Color(0xFFDCEBFB)

/** "Frozen for 6 days", or once it's out "27 days in the freezer". */
private fun Bag.cold(today: LocalDate): String? = coldDays(today)?.let { n -> val days = if (n == 1) "1 day" else "$n days"
    if (isFrozen) (if (n == 0) "Frozen today" else "Frozen for $days") else if (n == 0) null else "$days in the freezer" }

/** Null: not now. */
class BagActions(val back: () -> Unit, val empty: (() -> Unit)?, val undo: () -> Unit, val takeOut: () -> Unit, /** Waits for one, new or instead of the one it has. */ val tag: (() -> Unit)?, val untag: () -> Unit, val purchase: () -> Unit)

@Composable fun BagPage(b: Bag, p: Purchase?, today: LocalDate, on: BagActions) { var sure by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) { BackBar(on.back)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 6.dp, 18.dp, 18.dp)) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.tile)) {
                    Box(Modifier.fillMaxWidth().height(14.dp).background(if (b.isFrozen) C.iceLid else C.bag))
                    Column(Modifier.padding(17.dp, 17.dp, 17.dp, 16.dp)) { val old = age(b.ageDays(today)); val cold = b.cold(today)
                        if (old != null) T(old, 24, weight = W6, modifier = Modifier.asTitle())
                        if (cold != null) Row(Modifier.padding(top = if (old != null) 6.dp else 0.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 20, COLD_INK); T(cold, 17, COLD_INK, W6) }
                        Row(Modifier.fillMaxWidth().padding(top = if (old != null || cold != null) 14.dp else 0.dp).heightIn(52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            T(unit("${b.shownLeft}", "g", .55.em), 47, weight = W5, modifier = Modifier.weight(1f), font = Mono, height = 1.0, spacing = -.05, lines = 1)
                            if (b.emptied != null) Key("Not empty", tap = on.undo) else if (b.isFrozen) Key("Take it out", tap = on.takeOut)
                            else on.empty?.let { e -> Key("Empty") { if (b.leftTenths > SURE) sure = true else e() } }
                        }
                    }
                    if (b.tag != null || on.tag != null) Row(Modifier.fillMaxWidth().background(C.raised).heightIn(60.dp).padding(17.dp, 9.dp, 10.dp, 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Ic(R.drawable.ic_split_tag, 22, C.ice); T(if (b.tag != null) "Has a tag" else "No tag", 17, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        if (b.tag != null) Small("Remove", color = C.key, size = 17, height = 42.dp, label = "Remove the tag", onClick = on.untag)
                        on.tag?.let { Small(if (b.tag != null) "New" else "Add", color = C.key, size = 17, height = 42.dp, label = if (b.tag != null) "New tag" else "Add a tag", onClick = it) }
                    }
                }
                val cold = listOf("Frozen" to b.frozen, "Taken out" to b.thawed).mapNotNull { (l, d) -> d?.let { l to it.short(today) } }; if (cold.isNotEmpty()) Shown(cold, Modifier.padding(top = 18.dp))
                if (p != null) Column(Modifier.fillMaxWidth().padding(top = 18.dp).tap(onClick = on.purchase).padding(bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Purchase", 22, weight = W6, modifier = Modifier.asTitle()); Ic(R.drawable.ic_right, 20, C.mut) }
                    Shown(p.facts(today), Modifier.padding(top = 4.dp))
                }
            }
        }
        val e = on.empty; if (sure && e != null) Sure("Is this bag empty?", "It should still have ${b.shownLeft} g", { sure = false }) { Answer("It's empty") { sure = false; e() } }
    }
}
@Composable private fun Key(text: String, tap: () -> Unit) = Tile(color = C.press, onClick = tap) { T(text, 17, weight = W6, modifier = Modifier.padding(horizontal = 16.dp), lines = 1) }

/** The bags of a coffee, on its Edit page: each one opens its own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Bags(l: List<Bag>, open: (Bag) -> Unit) { T("Bags", 22, weight = W6, modifier = Modifier.padding(top = 26.dp, bottom = 8.dp).asTitle())
    // the pictures line up with the text, not the room around them that can be tapped too
    FlowRow(Modifier.fillMaxWidth().offset((-6).dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) { l.forEach { b ->
        Column(Modifier.heightIn(86.dp).tap((if (b.isFrozen) "Frozen bag" else "Bag") + " with ${b.shownLeft} g" + if (b.tag != null) ", has a tag" else "") { open(b) }.padding(6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
            MiniBag(b.shownLeft, b.isFrozen); if (b.tag != null) Ic(R.drawable.ic_split_tag, 22, C.ice)
        }
    } }
}
