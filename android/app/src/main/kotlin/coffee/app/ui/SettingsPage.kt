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
import coffee.app.ble.Charge
import coffee.app.ble.Link
import coffee.app.data.*
import coffee.core.*
import java.time.*

data class Device(val name: String, val link: Link, /** The last one known. */ val battery: Charge?, val connect: (Boolean) -> Unit)
class ServerLine(val address: String, val state: Sync, val today: LocalDate, val busy: Boolean, val connect: (String) -> Unit, val unlock: (String) -> Unit, val disconnect: () -> Unit, val keepPhone: () -> Unit, val takeServer: () -> Unit, val retry: () -> Unit)
private val COUNTS = mapOf(Grinder.Ode2 to "5.0, 5.1, 5.2, 6.0", Grinder.C3Esp to "1.3.0, 1.3.1, 1.3.2, 1.4.0", Grinder.C40 to "23, 24, 25", Grinder.KUltra to "7.4, 7.5, 7.6", Grinder.Encore to "21, 22, 23", Grinder.K6 to "89, 90, 91")

/** One box per group, a line per setting. A tap folds the setting out in place, one at a time. */
@Composable fun SettingsPage(lib: Library, scale: Device, thermometer: Device, server: ServerLine, room: Dp, set: ((Settings) -> Settings) -> Unit, profile: (Long) -> Unit, newProfile: () -> Unit, words: () -> Unit, currency: () -> Unit, person: () -> Unit, /** Of this phone only. */ look: (Look) -> Unit) = Column(Modifier.fillMaxSize()) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }; val s = lib.settings
    TopBar("Settings")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp + room).imePadding()) {
        @Composable fun line(name: String, icon: @Composable () -> Unit, value: @Composable () -> Unit, first: Boolean = false, body: @Composable ColumnScope.() -> Unit) = Fold(name, icon, value, open == name, first, { open = if (open == name) "" else name }, body)
        @Composable fun head(t: String, top: Int = 22) = T(t, 20, weight = W6, modifier = Modifier.padding(top = top.dp, bottom = 10.dp).asTitle())
        @Composable fun text(t: String) = T(t, 16, C.label, lines = 1)
        @Composable fun icon(id: Int) = Ic(id, 27, C.soft)
        val box = Modifier.fillMaxWidth().clip(corner(20)).background(C.tile)
        head("Gear", 0); Column(box) {
            line("Brewers", { icon(R.drawable.ic_brewer_v60) }, { text("${s.brewers.size}") }, true) { Own(s.brewers, Brewer.entries, { it.title }, { it.icon }, { null }) { l -> set { it.copy(brewers = l) } } }
            line("Grinders", { icon(R.drawable.ic_grinder_ode2) }, { text("${s.grinders.size}") }) { Own(s.grinders, Grinder.entries, { it.title }, { it.icon }, { COUNTS[it] }) { l -> set { it.copy(grinders = l) } } }
            line("Scale", { icon(R.drawable.ic_set_scale) }, { Status(scale) }) { DeviceRow(scale, server.today) }
            line("Thermometer", { icon(R.drawable.ic_set_thermometer) }, { Status(thermometer) }) { DeviceRow(thermometer, server.today) }
        }
        head("Brewing"); Column(box) {
            line("Pour profiles", { ProfilePicture(Profile.defaults[0], 27, 27, C.soft) }, { text("${lib.profiles.size}") }, true) {
                Column(Modifier.fillMaxWidth().clip(corner(15)).background(C.inner)) { lib.profiles.forEachIndexed { i, p -> if (i > 0) Rule(C.hair); OpensOut("profile ${p.id}", C.inner, Modifier.fillMaxWidth().tap(onClick = { profile(p.id) })) { Row(Modifier.fillMaxWidth().heightIn(58.dp).padding(14.dp, 7.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { ProfilePicture(p, 36, 30); T(p.name, 17, weight = W5, modifier = Modifier.weight(1f)); if (!p.free) T(clock(p.ends().last()), 16, C.label, font = Digits); Ic(R.drawable.ic_right, 20, C.off) } } } }
                AddRow(listOf("New profile")) { newProfile() }
            }
            line("Extra water", { icon(R.drawable.ic_set_water) }, { text("${s.extraG} g") }) { Step2("Extra water", unit("${s.extraG}", "g", 17.sp)) { d -> set { it.copy(extraG = (it.extraG + 5 * d).coerceIn(0, 60)) } } }
            line("Rating reminder", { icon(R.drawable.ic_set_reminder) }, { text(s.reminderMin?.let { "$it min" } ?: "Off") }) { Step2("Rating reminder", s.reminderMin?.let { unit("$it", "min", 17.sp) } ?: AnnotatedString("Off")) { d -> set { x -> x.copy(reminderMin = ((x.reminderMin ?: 0) + 5 * d).coerceIn(0, 60).takeIf { it > 0 }) } } }
            Rule(C.seam)
            OpensOut("words", C.tile, Modifier.fillMaxWidth().tap(onClick = words)) { SetRow("Taste words", { icon(R.drawable.ic_set_words) }) { text("${lib.words.count { !it.archived }}"); Ic(R.drawable.ic_right, 20, C.mut) } }
        }
        head("App"); Column(box) {
            Switch("Animations", R.drawable.ic_set_motion, s.motion) { set { it.copy(motion = !it.motion) } }
            line("Look", { icon(R.drawable.ic_set_look) }, { text(LocalLook.current.title) }) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { val now = LocalLook.current; Look.entries.forEach { l -> Sample(l, l == now, Modifier.weight(1f)) { look(l) } } } }
            Rule(C.seam); OpensOut("currency", C.tile, Modifier.fillMaxWidth().tap(onClick = currency)) { SetRow("Currency", { icon(R.drawable.ic_set_money) }) { text(s.currency); Ic(R.drawable.ic_right, 20, C.mut) } }
            if (lib.others.isNotEmpty()) { Rule(C.seam); Switch("Month’s cost for everyone", R.drawable.ic_people, s.everyone) { set { it.copy(everyone = !it.everyone) } } }
            if (!lib.nobody) { Rule(C.seam); SetRow("This phone", { icon(R.drawable.ic_set_phone) }, Modifier.tap(onClick = person)) { text(lib.name(lib.who)); Ic(R.drawable.ic_right, 20, C.mut) } }
            line("Server", { icon(R.drawable.ic_set_server) }, { ServerState(server) }) { ServerBody(server) }
        }
    }
}
/** What costs are shown in, or what one bag was paid in. */
@Composable fun CurrencyPage(now: String, back: () -> Unit, set: (String) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) { var find by remember { mutableStateOf("") }
    androidx.activity.compose.BackHandler(onBack = back); BackBar(back); Column(Modifier.padding(horizontal = 18.dp)) { Title("Currency"); Search(find) { find = it } }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 24.dp)) {
        val fit = Money.names.filterKeys { Money.finds(it, find) }; if (fit.isEmpty()) Nothing()
        // what's used most here comes first, but a few that were searched for need no parts
        (if (fit.isEmpty()) emptyList() else if (find.isBlank()) listOf(Money.near, fit - Money.near.keys) else listOf(fit)).forEachIndexed { i, l -> if (i > 0) T("Others", 21, weight = W6, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp).asTitle())
            Column(Modifier.fillMaxWidth().background(C.tile, corner(18)).padding(horizontal = 15.dp, vertical = 4.dp)) { l.entries.forEachIndexed { k, (c, name) -> if (k > 0) Rule()
                Row(Modifier.fillMaxWidth().heightIn(54.dp).tap(selected = c == now) { set(c) }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(name, 17, weight = if (c == now) W6 else W5, modifier = Modifier.weight(1f), height = 1.15); T(c, 16, C.label, font = Digits, lines = 1); Box(Modifier.size(20.dp).ticked(c == now)) }
            } }
        }
    }
}
/** Asked once there's a server, and to see or change in the settings, then with [back]. */
@Composable fun WhosePage(lib: Library, back: (() -> Unit)?, pick: (Long) -> Unit, new: (String) -> Unit, rename: (String) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) { val l = lib.people.filter { it.name.isNotEmpty() }
    if (back != null) BackBar(back) else Spacer(Modifier.height(58.dp))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 24.dp)) { Title("Whose phone is this?", below = 16.dp)
        if (l.isNotEmpty()) { Column(Modifier.fillMaxWidth().background(C.tile, corner(18)).padding(horizontal = 15.dp, vertical = 4.dp)) { l.forEachIndexed { i, p -> val on = back != null && p.id == lib.who; if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().heightIn(58.dp).tap(selected = on) { pick(p.id) }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(p.name, 18, weight = if (on) W6 else W5, modifier = Modifier.weight(1f)); Box(Modifier.size(20.dp).ticked(on)) }
        } }; T("Someone new", 21, weight = W6, modifier = Modifier.padding(top = 24.dp).asTitle()) }
        WordInput("Name", 16, onAdd = new)
        if (back != null) { T("Correct the name", 21, weight = W6, modifier = Modifier.padding(top = 24.dp).asTitle()); Field("Name", lib.name(lib.who), most = 16, last = true, onChange = rename) }
    }
}
/** A look, small, in its own colours and letters. */
@Composable private fun Sample(l: Look, on: Boolean, modifier: Modifier, pick: () -> Unit) { val edge = if (on) C.button else C.hair; val corner = round(15)
    Column(modifier.border(if (on) 3.dp else 1.5.dp, edge, RoundedCornerShape(corner)).tap(selected = on, onClick = pick).padding(9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalLook provides l) { Box(Modifier.fillMaxWidth().height(96.dp).background(C.black, corner(12)).padding(12.dp), Alignment.Center) {
            pictures?.Rated(Rating.OK, emptyList(), Modifier.fillMaxSize()) ?: Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { listOf(TasteGroup.DarkFruit, TasteGroup.RedFruit, TasteGroup.Tea).forEach { Box(Modifier.fillMaxWidth().height(17.dp).background(C.tastes.getValue(it), corner(5))) } } } }
        T(l.title, 16, weight = W5, lines = 1)
    }
}
/** A line of a box: what it is, and on the right how it is. */
@Composable private fun SetRow(name: String, icon: @Composable () -> Unit, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().heightIn(56.dp).then(modifier).padding(14.dp, 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { icon(); T(name, 17, weight = W5, modifier = Modifier.weight(1f)); end() }
/** A line that's only on or off: a tap changes it, nothing folds out. */
@Composable private fun Switch(name: String, icon: Int, on: Boolean, tap: () -> Unit) = SetRow(name, { Ic(icon, 27, C.soft) }, Modifier.tap(onClick = tap).semantics { stateDescription = if (on) "On" else "Off" }) {
    Box(Modifier.size(50.dp, 30.dp).background(if (on) C.button else C.key, corner(10)).padding(4.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(22.dp).background(if (on) C.dark else C.label, corner(7))) }
}
@Composable private fun Fold(name: String, icon: @Composable () -> Unit, value: @Composable () -> Unit, open: Boolean, first: Boolean, tap: () -> Unit, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().showsAll(open)) {
    if (!first) Rule(C.seam)
    SetRow(name, icon, Modifier.tap(onClick = tap).semantics { stateDescription = if (open) "Open" else "Closed" }) { if (!open) value(); Ic(R.drawable.ic_down, 20, C.mut, Modifier.rotate(turned(open))) }
    Unfold(open) { Column(Modifier.fillMaxWidth().padding(12.dp, 2.dp, 12.dp, 14.dp), content = body) }
}
private fun time(at: Long, today: LocalDate) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { if (it.toLocalDate() == today) "%d:%02d".format(it.hour, it.minute) else it.toLocalDate().short(today) }
@Composable private fun ServerState(s: ServerLine) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { val x = s.state
    Lamp(when (x) { is Sync.Done -> C.good; Sync.Off, is Sync.Away -> C.off; else -> C.rate })
    T(when (x) { Sync.Off -> "Off"; Sync.Looking -> "Looking"; is Sync.Done -> "Saved ${time(x.at, s.today)}"; is Sync.Away -> if (x.at > 0) "Last ${time(x.at, s.today)}" else "Not found"; is Sync.Ask -> "Choose"; is Sync.Trouble -> "Problem"; is Sync.Locked -> "Secret" }, 16, C.label) }
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun ServerBody(s: ServerLine) { val x = s.state
    if (s.address.isEmpty()) return WordInput("nas or 192.168.1.20", 200, Server::address) { s.connect(it) }
    Row(Modifier.fillMaxWidth().padding(5.dp, 2.dp, 4.dp, 0.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(s.address.substringAfter("://"), 17, weight = W5)
            T(when (x) { Sync.Off, Sync.Looking -> "Looking"; is Sync.Done -> "Saved ${time(x.at, s.today)}"; is Sync.Away -> if (x.at > 0) "Can't be reached now, last saved ${time(x.at, s.today)}" else "Can't be reached"; is Sync.Ask -> "Has other data than this phone"; is Sync.Trouble -> x.text; is Sync.Locked -> if (x.wrong) "That’s not its secret" else "Asks for its secret" }, 15, C.label, height = 1.25, modifier = Modifier.padding(top = 3.dp)) }
        if (x is Sync.Away || x is Sync.Trouble) Small("Try again", color = C.key) { s.retry() }
        Small("Disconnect", color = C.key) { s.disconnect() }
    }
    if (x is Sync.Locked) { val into = remember { BringIntoViewRequester() }; LaunchedEffect(Unit) { into.bringIntoView() }
        Box(Modifier.bringIntoViewRequester(into).padding(bottom = 14.dp)) { WordInput("Secret", 200, { it.trim().ifEmpty { null } }) { s.unlock(it) } } }
    if (x is Sync.Ask) { val into = remember { BringIntoViewRequester() }; LaunchedEffect(x) { into.bringIntoView() }
        Column(Modifier.bringIntoViewRequester(into).padding(top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        @Composable fun one(title: String, coffees: Int, brews: Int, note: String?, on: () -> Unit) = Row(Modifier.fillMaxWidth().background(C.inner, corner(15)).padding(14.dp, 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(title, 17, weight = W5); T("$coffees ${if (coffees == 1) "coffee" else "coffees"}, $brews ${if (brews == 1) "brew" else "brews"}" + note?.let { "\n$it" }.orEmpty(), 15, C.label, height = 1.3, modifier = Modifier.padding(top = 3.dp)) }
            Small("Keep", color = C.key, enabled = !s.busy, label = "Keep $title", onClick = on) }
        one("The server's data", x.there.coffees, x.there.brews, "Saved ${time(x.there.at, s.today)}", s.takeServer)
        // an empty phone has nothing worth keeping
        if (x.coffees + x.brews > 0) one("This phone's data", x.coffees, x.brews, null, s.keepPhone)
    } }
}
@Composable @ReadOnlyComposable private fun Device.color() = when (link) { Link.On -> C.good; Link.Connecting -> C.rate; Link.Off -> C.off }
@Composable private fun Status(d: Device) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Lamp(d.color()); T(when (d.link) { Link.On -> d.battery?.let { "${it.percent}%" } ?: "On"; Link.Connecting -> "Looking"; Link.Off -> d.battery?.let { "Off, ${it.percent}%" } ?: "Off" }, 16, C.label) }
@Composable private fun DeviceRow(d: Device, today: LocalDate) = Row(Modifier.fillMaxWidth().padding(5.dp, 2.dp, 4.dp, 0.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(d.name, 17, weight = W5); T(when (d.link) { Link.On -> "Connected"; Link.Connecting -> "Looking"; Link.Off -> "Not connected" }, 15, C.label, modifier = Modifier.padding(top = 3.dp))
        d.battery?.let { T("Battery ${it.percent}%" + if (d.link == Link.On) "" else " ${dayOf(it.at).dayName(today)}", 15, C.label) } }
    if (d.link == Link.Off) Small("Connect", chosen = true) { d.connect(true) } else Small(if (d.link == Link.On) "Disconnect" else "Stop", color = C.key) { d.connect(false) }
}
/** A value with − and +, in a box of its own. */
@Composable private fun Step2(label: String, value: AnnotatedString, color: Color = C.inner, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(58.dp).background(color, corner(15)).padding(start = 15.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    T(value, 25, weight = W5, modifier = Modifier.weight(1f), font = Digits, lines = 1); Bits(label, by = by)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AddRow(l: List<String>, add: (Int) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l.forEachIndexed { i, t -> Row(Modifier.heightIn(46.dp).border(1.5.dp, C.edge, corner(14)).tap("Add $t") { add(i) }.padding(14.dp, 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_plus, 15); T(t, 16, weight = W5) } } }

/** What's owned: sorted by dragging the handle, removed with ×, and the rest to add. */
@Composable private fun <X : Any> Own(l: List<X>, all: List<X>, name: (X) -> String, icon: (X) -> Int, sub: (X) -> String?, set: (List<X>) -> Unit) {
    // changed here first: the saved list comes back a moment later
    val s = remember { Sorter(l) }; LaunchedEffect(l) { s.sync(l) }; fun save() = set(s.list.toList())
    Column(Modifier.fillMaxWidth().clip(corner(15)).background(C.inner)) {
        s.list.forEachIndexed { i, x -> key(x) { val held = s.held == x
            if (i > 0) Rule(C.hair)
            Row(Modifier.fillMaxWidth().sorted(s, x, held).background(if (held) C.hair else C.inner).heightIn(58.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Grip(s, x, name(x), Modifier.size(40.dp, 52.dp), ::save)
                Ic(icon(x), 34); Column(Modifier.weight(1f).padding(13.dp, 8.dp, 4.dp, 8.dp)) { T(name(x), 17, weight = W5, height = 1.2); sub(x)?.let { T(it, 14, C.label, modifier = Modifier.padding(top = 2.dp)) } }
                if (s.list.size > 1) Box(Modifier.size(48.dp, 52.dp).tap("Remove ${name(x)}") { s.list.remove(x); save() }, Alignment.Center) { Ic(R.drawable.ic_cross, 18, C.mut) }
            }
        } }
    }
    val rest = all - s.list.toSet(); if (rest.isNotEmpty()) AddRow(rest.map(name)) { s.list.add(rest[it]); save() }
}

/** One profile: every pour has its target and its time. Each tap is saved. */
@Composable fun ProfilePage(p: Profile, last: Boolean, back: () -> Unit, save: (Profile) -> Unit, delete: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back); val ends = p.ends(); fun set(i: Int, x: Pour) = save(p.copy(pours = p.pours.mapIndexed { j, y -> if (i == j) x else y }))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        Title(p.name)
        Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { ProfilePicture(p, 110, 84); if (!p.free) T(clock(ends.last()), 26, weight = W5, font = Digits) }
        p.pours.forEachIndexed { i, x -> val n = "Pour ${i + 1}"; val before = ends.getOrNull(i - 1)?.toInt() ?: 0
            Rule()
            Column(Modifier.padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(n, 18, weight = W6); Box(Modifier.size(46.dp).tap("Remove pour ${i + 1}") { save(p.copy(pours = p.pours.filterIndexed { j, _ -> j != i })) }, Alignment.Center) { Ic(R.drawable.ic_cross, 18, C.mut) } }
                val lo = p.pours.getOrNull(i - 1)?.times?.plus(.5) ?: .5; val hi = p.pours.getOrNull(i + 1)?.times?.minus(.5) ?: 20.0
                Step2("$n target", unit(Profile.times(x.times), "x", 17.sp), C.tile) { d -> set(i, x.copy(times = (x.times + .5 * d).coerceIn(lo, maxOf(lo, hi)))) }
                Row(Modifier.fillMaxWidth().background(C.tile, corner(15)).padding(5.dp), Arrangement.spacedBy(5.dp)) {
                    listOf("Lasts" to false, "Ends at" to true).forEach { (t, at) -> Box(Modifier.weight(1f).height(42.dp).background(if (x.endsAt == at) C.half else Color.Transparent, corner(11)).tap("$n $t", selected = x.endsAt == at) { if (x.endsAt != at) set(i, Pour(x.times, if (at) ends[i].toInt() else ends[i].toInt() - before, at)) }, Alignment.Center) { T(t, 16, weight = W5) } }
                }
                val least = if (x.endsAt) before + 5 else 5
                Step2("$n time", if (x.endsAt) AnnotatedString(clock(x.seconds.toDouble())) else unit("${x.seconds}", "s", 17.sp), C.tile) { d -> set(i, x.copy(seconds = (x.seconds + 5 * d).coerceIn(least, 600))) }
            }
        }
        AddRow(listOf("Pour")) { save(p.copy(pours = p.pours + Pour((p.pours.lastOrNull()?.times ?: 0.0) + 3, 30))) }
        if (!last) Delete("Delete profile", onClick = delete)
    }
}
