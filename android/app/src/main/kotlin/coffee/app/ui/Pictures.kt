package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.CoffeeView
import coffee.core.*
import java.time.LocalDate

/**
 * What a look draws, and where. Each one is as in the plain look unless a look has its own, so the pages never ask which one is on.
 * They only show what the app knows anyway. Nothing here can change a coffee or a brew.
 */
interface Pictures {
    /** [color]: one for all, on a coloured card. */
    @Composable fun Rating(r: Rating?, size: Dp, color: Color?, modifier: Modifier) { val look = C; Canvas(modifier.size(size)) { circle(r, center.x, center.y, this.size.minDimension, color = color, look = look) } }
    /** On a brew's page, beside how it was. [tastes]: what the coffee tastes of. */
    @Composable fun Rated(r: Rating, tastes: List<String>) = Circle(r, 34)
    /** Above the three to choose from. */
    @Composable fun ToRate(r: Rating?, tastes: List<String>) {}

    /** Above a coffee's large card. [today]: on the first page. */
    @Composable fun Above(v: CoffeeView, today: LocalDate?) {}
    /** Room beside the name, for the heart and what else is there. */ val besideName: Dp get() = 40.dp
    /** What a coffee tastes of. [line]: the words. */
    @Composable fun Tastes(words: List<String>, large: Boolean, line: @Composable () -> Unit) = line()
    /** At the bottom of a small tile. [grams]: null if there's no open bag. */
    @Composable fun ColumnScope.Foot(v: CoffeeView, grams: (@Composable () -> Unit)?) { if (grams != null) { Spacer(Modifier.weight(1f)); Box(Modifier.padding(top = 10.dp)) { grams() } } }
    /** Beside a coffee that's finished. */
    @Composable fun Finished() = Ic(R.drawable.ic_husk, 30, C.husk, h = 36)
    /** Where there's nothing to show. */
    @Composable fun Nothing(text: String, top: Dp) = T(text, 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = top))

    /** In the middle while something is weighed, heated or poured. */
    @Composable fun Live(scene: () -> Scene?, tastes: List<String>, modifier: Modifier) {}
    /** For a step of a brew or of a tea. Null: its icon. */
    fun step(s: Step): Painter? = null
    fun step(s: TeaStep): Painter? = null

    /** The look itself, small, where one is chosen. */
    @Composable fun Sample() = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { listOf(TasteGroup.DriedFruit, TasteGroup.Berry, TasteGroup.Green).forEach { Box(Modifier.fillMaxWidth().height(17.dp).background(C.tastes.getValue(it), corner(5))) } }
}
object PlainPictures : Pictures

/** A step's picture, or else its icon. Faint while it isn't [reached]. */
@Composable fun Drawn(p: Painter?, icon: Int, size: Number, color: Color, reached: Boolean = true) =
    // there's more in a picture than in an icon, so it's a little larger
    if (p != null) Image(p, null, Modifier.size((size.toFloat() * 1.15f).dp), alpha = if (reached) 1f else FAINT) else Ic(icon, size, if (reached) color else C.off)
const val FAINT = .35f
@Composable fun StepPicture(s: Step, size: Number) = Drawn(pictures.step(s), STEP_ICONS[s.place()], size, C.steps[s.place()])
