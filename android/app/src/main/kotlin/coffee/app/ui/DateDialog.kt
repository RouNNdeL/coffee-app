package coffee.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.*

private fun scheme(c: Palette) = (if (c.light) lightColorScheme() else darkColorScheme()).copy(primary = c.button, surfaceTint = c.button, onPrimary = c.dark, surfaceContainerHigh = c.tile, onSurface = c.ink, onSurfaceVariant = c.mut, outlineVariant = c.line, surface = c.tile, secondaryContainer = c.chosen, onSecondaryContainer = c.ink)
private fun LocalDate.utc() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** Google's calendar, the one other apps have too: the dialog that comes with the phone is drawn wrongly on Samsung's. Days up to [today], and not before [from]. [clear]: there needn't be a day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DateDialog(title: String, d: LocalDate?, today: LocalDate, clear: (() -> Unit)? = null, close: () -> Unit, from: LocalDate? = null, set: (LocalDate) -> Unit) = MaterialTheme(C.let { remember(it) { scheme(it) } }) {
    val until = remember(today, from) { object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.utc() && (from == null || utcTimeMillis >= from.utc()); override fun isSelectableYear(year: Int) = year <= today.year } }
    val s = rememberDatePickerState((d ?: today).utc(), yearRange = minOf(d?.year ?: today.year, today.year - 10)..today.year, selectableDates = until); val look = DatePickerDefaults.colors(containerColor = C.tile)
    @Composable fun button(t: String, on: Boolean = true, tap: () -> Unit) = TextButton({ tap(); close() }, enabled = on, colors = ButtonDefaults.textButtonColors(contentColor = C.ink)) { T(t, 17, if (on) C.ink else C.off, W6) }
    DatePickerDialog(close, { button("OK", s.selectedDateMillis != null) { s.selectedDateMillis?.let { set(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } } }, dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { if (d != null && clear != null) button("Clear", tap = clear); button("Cancel") {} } }, colors = look) {
        DatePicker(s, title = { T(title, 15, C.mut, modifier = Modifier.padding(24.dp, 18.dp, 12.dp, 0.dp)) }, showModeToggle = false, colors = look)
    }
}
