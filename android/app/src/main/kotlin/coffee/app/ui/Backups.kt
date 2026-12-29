package coffee.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coffee.app.data.*
import java.time.LocalDate

/** What the line in the settings does. [import]: null while a brew runs. */
class BackupLine(val export: () -> Unit, val import: (() -> Unit)?)
/** Android asks which file. [say]: how it went. [got]: what's in the file to import. */
@Composable fun backupLine(b: Backup, today: LocalDate, running: Boolean, launch: (suspend () -> Unit) -> Unit, say: (String) -> Unit, got: (Copy) -> Unit): BackupLine {
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { to -> if (to != null) launch { say(b.save(to)) } }
    // any file: not every app that keeps files knows what JSON is
    val load = rememberLauncherForActivityResult(OpenDocument()) { from -> if (from != null) launch { b.read(from, say)?.let(got) } }
    return BackupLine({ save.launch("coffee-$today.json") }, if (running) null else ({ load.launch(arrayOf("*/*")) }))
}
@Composable fun rememberBackup(repo: Repo): Backup { val files = LocalContext.current.applicationContext.contentResolver; return remember(repo) { Backup(repo, files) } }

@Composable fun BackupBody(b: BackupLine) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Tile(Modifier.weight(1f), C.key, onClick = b.export) { T("Export", 17, weight = W5) }
    Tile(Modifier.weight(1f), C.key, enabled = b.import != null, onClick = { b.import?.invoke() }) { T("Import", 17, if (b.import != null) C.ink else C.off, W5) }
}
fun counted(coffees: Int, brews: Int) = "$coffees ${if (coffees == 1) "coffee" else "coffees"}, $brews ${if (brews == 1) "brew" else "brews"}"
/** Before a backup takes the place of everything. [shared]: there's a server that passes it on. */
@Composable fun ReplacePopup(c: Copy, lib: Library, today: LocalDate, shared: Boolean, close: () -> Unit, replace: () -> Unit) {
    fun about(coffees: Int, brews: List<BrewRow>) = counted(coffees, brews.size) + brews.maxOfOrNull { it.at }?.let { ", the last ${dayOf(it).dayName(today)}" }.orEmpty()
    Sure("Replace everything?", listOfNotNull("Backup: ${about(c.coffees.size, c.brews)}", "Now: ${about(lib.coffees.size, lib.all)}", if (shared) "The server and the other phones get it too." else null).joinToString("\n"), close, "Replace", tap = replace)
}
