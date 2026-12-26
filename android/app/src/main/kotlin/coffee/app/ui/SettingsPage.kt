package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import coffee.app.R
import coffee.app.ble.Link
import coffee.app.data.*
import coffee.core.*
import java.time.*

data class Device(val name: String, val link: Link, val battery: Int?, val connect: (Boolean) -> Unit)
class ServerLine(val address: String, val state: Sync, val today: LocalDate, val busy: Boolean, val connect: (String) -> Unit, val disconnect: () -> Unit, val keepPhone: () -> Unit, val takeServer: () -> Unit, val retry: () -> Unit)
private val INNER = Color(0xFF2A2A2E)
private val COUNTS = mapOf(Grinder.Ode2 to "5.0, 5.1, 5.2, 6.0", Grinder.C3Esp to "1.3.0, 1.3.1, 1.3.2, 1.4.0", Grinder.C40 to "23, 24, 25", Grinder.KUltra to "7.4, 7.5, 7.6", Grinder.Encore to "21, 22, 23", Grinder.K6 to "89, 90, 91")

/** One box per group, a line per setting. A tap folds the setting out in place, one at a time. */
@Composable fun SettingsPage(lib: Library, scale: Device, thermometer: Device, server: ServerLine, room: Dp, set: ((Settings) -> Settings) -> Unit, profile: (Long) -> Unit, newProfile: () -> Unit) = Column(Modifier.fillMaxSize()) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }; val s = lib.settings
    TopBar("Settings")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp + room).imePadding()) {
        @Composable fun line(name: String, icon: @Composable () -> Unit, value: @Composable () -> Unit, first: Boolean = false, body: @Composable ColumnScope.() -> Unit) = Fold(name, icon, value, open == name, first, { open = if (open == name) "" else name }, body)
        @Composable fun head(t: String, top: Int = 22) = T(t, 20, weight = W6, modifier = Modifier.padding(top = top.dp, bottom = 10.dp))
        @Composable fun text(t: String) = T(t, 16, Color(0xFFA3A1A5), lines = 1)
        @Composable fun icon(id: Int) = Ic(id, 27, C.soft)
        val box = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.tile)
        head("Gear", 0); Column(box) {
            line("Brewers", { icon(R.drawable.ic_brewer_v60) }, { text("${s.brewers.size}") }, true) { Own(s.brewers, Brewer.entries, { it.title }, { it.icon }, { null }) { l -> set { it.copy(brewers = l) } } }
            line("Grinders", { icon(R.drawable.ic_grinder_ode2) }, { text("${s.grinders.size}") }) { Own(s.grinders, Grinder.entries, { it.title }, { it.icon }, { COUNTS[it] }) { l -> set { it.copy(grinders = l) } } }
            line("Scale", { icon(R.drawable.ic_set_scale) }, { Status(scale) }) { DeviceRow(scale) }
            line("Thermometer", { icon(R.drawable.ic_set_thermometer) }, { Status(thermometer) }) { DeviceRow(thermometer) }
        }
        head("Brewing"); Column(box) {
            line("Pour profiles", { ProfilePicture(Profile.defaults[0], 27, 27, C.soft) }, { text("${lib.profiles.size}") }, true) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(INNER)) { lib.profiles.forEachIndexed { i, p -> if (i > 0) Rule(); OpensOut("profile ${p.id}", Modifier.fillMaxWidth().tap(onClick = { profile(p.id) })) { Row(Modifier.fillMaxWidth().heightIn(58.dp).padding(14.dp, 7.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { ProfilePicture(p, 36, 30); T(p.name, 17, weight = W5, modifier = Modifier.weight(1f)); if (!p.free) T(clock(p.ends().last()), 16, Color(0xFFA3A1A5), font = Mono); Ic(R.drawable.ic_right, 20, C.off) } } } }
                AddRow(listOf("New profile")) { newProfile() }
            }
            line("Extra water", { icon(R.drawable.ic_set_water) }, { text("${s.extraG} g") }) { Step2("Extra water", unit("${s.extraG}", "g", 17.sp)) { d -> set { it.copy(extraG = (it.extraG + 5 * d).coerceIn(0, 60)) } } }
            line("Rating reminder", { icon(R.drawable.ic_set_reminder) }, { text(s.reminderMin?.let { "$it min" } ?: "Off") }) { Step2("Rating reminder", s.reminderMin?.let { unit("$it", "min", 17.sp) } ?: AnnotatedString("Off")) { d -> set { x -> x.copy(reminderMin = ((x.reminderMin ?: 0) + 5 * d).coerceIn(0, 60).takeIf { it > 0 }) } } }
            line("Taste words", { icon(R.drawable.ic_set_words) }, { text("${s.words.size}") }) {
                @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { s.words.forEach { w -> Row(Modifier.heightIn(44.dp).background(INNER, RoundedCornerShape(13.dp)).tap("Remove $w") { set { it.copy(words = it.words - w) } }.padding(14.dp, 6.dp, 11.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(w, 16, weight = W5); Ic(R.drawable.ic_cross, 15, C.mut) } } }
                WordInput("New word") { w -> set { x -> if (x.words.any { it.equals(w, true) }) x else x.copy(words = x.words + w) } }
            }
        }
        head("App"); Column(box) {
            Switch("Animations", R.drawable.ic_set_motion, s.motion) { set { it.copy(motion = !it.motion) } }
            line("Server", { icon(R.drawable.ic_set_server) }, { ServerState(server) }) { ServerBody(server) }
        }
    }
}
/** A line that's only on or off: a tap changes it, nothing folds out. */
@Composable private fun Switch(name: String, icon: Int, on: Boolean, tap: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(56.dp).tap(onClick = tap).semantics { stateDescription = if (on) "On" else "Off" }.padding(14.dp, 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
    Ic(icon, 27, C.soft); T(name, 17, weight = W5, modifier = Modifier.weight(1f))
    Box(Modifier.size(50.dp, 30.dp).background(if (on) C.ink else Color(0xFF3D3D43), RoundedCornerShape(10.dp)).padding(4.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(22.dp).background(if (on) C.dark else Color(0xFFA3A1A5), RoundedCornerShape(7.dp))) }
}
@Composable private fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3A3A40)))
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Fold(name: String, icon: @Composable () -> Unit, value: @Composable () -> Unit, open: Boolean, first: Boolean, tap: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val into = remember { BringIntoViewRequester() }; val moves = LocalMotion.current; LaunchedEffect(open) { if (open) { if (moves) kotlinx.coroutines.delay(FOLD + 30L); into.bringIntoView() } }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(into)) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2F2F34)))
        Row(Modifier.fillMaxWidth().heightIn(56.dp).tap(onClick = tap).semantics { stateDescription = if (open) "Open" else "Closed" }.padding(14.dp, 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { icon(); T(name, 17, weight = W5, modifier = Modifier.weight(1f)); if (!open) value(); Ic(R.drawable.ic_down, 20, C.mut, Modifier.rotate(turned(open))) }
        Unfold(open) { Column(Modifier.fillMaxWidth().padding(12.dp, 2.dp, 12.dp, 14.dp), content = body) }
    }
}
private fun time(at: Long, today: LocalDate) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { if (it.toLocalDate() == today) "%d:%02d".format(it.hour, it.minute) else it.toLocalDate().short() }
@Composable private fun ServerState(s: ServerLine) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { val x = s.state
    Box(Modifier.size(9.dp).background(when (x) { is Sync.Done -> Color(0xFF6FBF73); Sync.Off, is Sync.Away -> C.off; else -> C.rate }, CircleShape))
    T(when (x) { Sync.Off -> "Off"; Sync.Looking -> "Looking"; is Sync.Done -> "Saved ${time(x.at, s.today)}"; is Sync.Away -> if (x.at > 0) "Last ${time(x.at, s.today)}" else "Not found"; is Sync.Ask -> "Choose"; is Sync.Trouble -> "Problem" }, 16, Color(0xFFA3A1A5)) }
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun ServerBody(s: ServerLine) { val x = s.state
    if (s.address.isEmpty()) return WordInput("nas or 192.168.1.20", 200, Server::address) { s.connect(it) }
    Row(Modifier.fillMaxWidth().padding(5.dp, 2.dp, 4.dp, 0.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(s.address.substringAfter("://"), 17, weight = W5)
            T(when (x) { Sync.Off, Sync.Looking -> "Looking"; is Sync.Done -> "Saved ${time(x.at, s.today)}"; is Sync.Away -> if (x.at > 0) "Can't be reached now, last saved ${time(x.at, s.today)}" else "Can't be reached"; is Sync.Ask -> "Has other data than this phone"; is Sync.Trouble -> x.text }, 15, Color(0xFFA3A1A5), height = 1.25, modifier = Modifier.padding(top = 3.dp)) }
        if (x is Sync.Away || x is Sync.Trouble) Small("Try again", color = Color(0xFF3D3D43)) { s.retry() }
        Small("Disconnect", color = Color(0xFF3D3D43)) { s.disconnect() }
    }
    if (x is Sync.Ask) { val into = remember { BringIntoViewRequester() }; LaunchedEffect(x) { into.bringIntoView() }
        Column(Modifier.bringIntoViewRequester(into).padding(top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        @Composable fun one(title: String, coffees: Int, brews: Int, note: String?, on: () -> Unit) = Row(Modifier.fillMaxWidth().background(INNER, RoundedCornerShape(15.dp)).padding(14.dp, 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(title, 17, weight = W5); T("$coffees ${if (coffees == 1) "coffee" else "coffees"}, $brews ${if (brews == 1) "brew" else "brews"}" + note?.let { "\n$it" }.orEmpty(), 15, Color(0xFFA3A1A5), height = 1.3, modifier = Modifier.padding(top = 3.dp)) }
            Small("Keep", color = Color(0xFF3D3D43), enabled = !s.busy, label = "Keep $title", onClick = on) }
        one("The server's data", x.there.coffees, x.there.brews, "Saved ${time(x.there.at, s.today)}", s.takeServer)
        // an empty phone has nothing worth keeping
        if (x.coffees + x.brews > 0) one("This phone's data", x.coffees, x.brews, null, s.keepPhone)
    } }
}
private fun Device.color() = when (link) { Link.On -> Color(0xFF6FBF73); Link.Connecting -> C.rate; Link.Off -> C.off }
@Composable private fun Status(d: Device) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).background(d.color(), CircleShape)); T(when (d.link) { Link.On -> d.battery?.let { "$it%" } ?: "On"; Link.Connecting -> "Looking"; Link.Off -> "Off" }, 16, Color(0xFFA3A1A5)) }
@Composable private fun DeviceRow(d: Device) = Row(Modifier.fillMaxWidth().padding(5.dp, 2.dp, 4.dp, 0.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Column { T(d.name, 17, weight = W5); T(when (d.link) { Link.On -> "Connected"; Link.Connecting -> "Looking"; Link.Off -> "Not connected" }, 15, Color(0xFFA3A1A5), modifier = Modifier.padding(top = 3.dp)) }
    if (d.link == Link.Off) Small("Connect", chosen = true) { d.connect(true) } else Small(if (d.link == Link.On) "Disconnect" else "Stop", color = Color(0xFF3D3D43)) { d.connect(false) }
}
/** − value + */
@Composable fun Step2(label: String, value: AnnotatedString, color: Color = INNER, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(58.dp).background(color, RoundedCornerShape(15.dp)).padding(5.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Small("−", Modifier.width(58.dp), color = Color(0xFF3D3D43), size = 25, height = 48.dp, label = "$label: less") { by(-1) }; T(value, 25, weight = W5, font = Mono); Small("+", Modifier.width(58.dp), color = Color(0xFF3D3D43), size = 25, height = 48.dp, label = "$label: more") { by(1) }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AddRow(l: List<String>, add: (Int) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l.forEachIndexed { i, t -> Row(Modifier.heightIn(46.dp).border(1.5.dp, Color(0xFF55535A), RoundedCornerShape(14.dp)).tap("Add $t") { add(i) }.padding(14.dp, 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_plus, 15); T(t, 16, weight = W5) } } }

/** What's owned: sorted by dragging the handle, removed with ×, and the rest to add. */
@Composable private fun <X : Any> Own(l: List<X>, all: List<X>, name: (X) -> String, icon: (X) -> Int, sub: (X) -> String?, set: (List<X>) -> Unit) {
    var order by remember(l) { mutableStateOf(l) }; var held by remember { mutableStateOf<X?>(null) }; var shift by remember { mutableFloatStateOf(0f) }; val heights = remember { mutableMapOf<X, Int>() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(INNER)) {
        order.forEachIndexed { i, x -> key(x) {
            if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().onSizeChanged { heights[x] = it.height }.zIndex(if (held == x) 1f else 0f).graphicsLayer { translationY = if (held == x) shift else 0f }.background(if (held == x) Color(0xFF3A3A40) else INNER).heightIn(58.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp, 52.dp).semantics { contentDescription = "Move ${name(x)}" }.pointerInput(x) { detectDragGestures({ held = x; shift = 0f }, { held = null; set(order) }, { held = null; order = l }) { c, d -> c.consume(); shift += d.y
                    val n = order.indexOf(x); val up = order.getOrNull(n - 1); val down = order.getOrNull(n + 1)
                    if (up != null && shift < -heights.getValue(up) / 2) { order = order - x; order = order.take(n - 1) + x + order.drop(n - 1); shift += heights.getValue(up) } else if (down != null && shift > heights.getValue(down) / 2) { order = order - x; order = order.take(n + 1) + x + order.drop(n + 1); shift -= heights.getValue(down) }
                } }, Alignment.Center) { Ic(R.drawable.ic_grip, 20, C.off) }
                Ic(icon(x), 34); Column(Modifier.weight(1f).padding(13.dp, 8.dp, 4.dp, 8.dp)) { T(name(x), 17, weight = W5, height = 1.2); sub(x)?.let { T(it, 14, Color(0xFFA3A1A5), modifier = Modifier.padding(top = 2.dp)) } }
                if (order.size > 1) Box(Modifier.size(48.dp, 52.dp).tap("Remove ${name(x)}") { set(order - x) }, Alignment.Center) { Ic(R.drawable.ic_cross, 18, C.mut) }
            }
        } }
    }
    val rest = all - l.toSet(); if (rest.isNotEmpty()) AddRow(rest.map(name)) { set(l + rest[it]) }
}

/** One profile: every pour has its target and its time. Each tap is saved. */
@Composable fun ProfilePage(p: Profile, last: Boolean, back: () -> Unit, save: (Profile) -> Unit, delete: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back); val ends = p.ends(); fun set(i: Int, x: Pour) = save(p.copy(pours = p.pours.mapIndexed { j, y -> if (i == j) x else y }))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        Title(p.name)
        Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { ProfilePicture(p, 110, 84); if (!p.free) T(clock(ends.last()), 26, weight = W5, font = Mono) }
        p.pours.forEachIndexed { i, x -> val n = "Pour ${i + 1}"; val before = ends.getOrNull(i - 1)?.toInt() ?: 0
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            Column(Modifier.padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(n, 18, weight = W6); Box(Modifier.size(46.dp).tap("Remove pour ${i + 1}") { save(p.copy(pours = p.pours.filterIndexed { j, _ -> j != i })) }, Alignment.Center) { Ic(R.drawable.ic_cross, 18, C.mut) } }
                val lo = p.pours.getOrNull(i - 1)?.times?.plus(.5) ?: .5; val hi = p.pours.getOrNull(i + 1)?.times?.minus(.5) ?: 20.0
                Step2("$n target", unit(Profile.times(x.times), "x", 17.sp), C.tile) { d -> set(i, x.copy(times = (x.times + .5 * d).coerceIn(lo, maxOf(lo, hi)))) }
                Row(Modifier.fillMaxWidth().background(C.tile, RoundedCornerShape(15.dp)).padding(5.dp), Arrangement.spacedBy(5.dp)) {
                    listOf("Lasts" to false, "Ends at" to true).forEach { (t, at) -> Box(Modifier.weight(1f).height(42.dp).background(if (x.endsAt == at) Color(0xFF55555E) else Color.Transparent, RoundedCornerShape(11.dp)).tap("$n $t", selected = x.endsAt == at) { if (x.endsAt != at) set(i, Pour(x.times, if (at) ends[i].toInt() else ends[i].toInt() - before, at)) }, Alignment.Center) { T(t, 16, weight = W5) } }
                }
                val least = if (x.endsAt) before + 5 else 5
                Step2("$n time", if (x.endsAt) AnnotatedString(clock(x.seconds.toDouble())) else unit("${x.seconds}", "s", 17.sp), C.tile) { d -> set(i, x.copy(seconds = (x.seconds + 5 * d).coerceIn(least, 600))) }
            }
        }
        AddRow(listOf("Pour")) { save(p.copy(pours = p.pours + Pour((p.pours.lastOrNull()?.times ?: 0.0) + 3, 30))) }
        if (!last) Rare("Delete this profile", Modifier.padding(top = 20.dp), delete)
    }
}
