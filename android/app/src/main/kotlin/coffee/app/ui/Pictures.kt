package coffee.app.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import coffee.app.data.CoffeeView
import coffee.core.*
import java.time.LocalDate
import kotlin.math.max

/**
 * What a look has in pictures, and where they go. The pages ask for it with [pictures], and where a look has none they stay as they are.
 * They only show what the app knows anyway. Nothing here can change a coffee or a brew.
 */
interface Pictures {
    /** [due]: the colour of one that isn't rated yet. */
    @Composable fun Rating(r: Rating?, size: Dp, due: Color, modifier: Modifier)
    /** Above a coffee's large card, a little over its edge. [today]: on the first page, where it says something. */
    @Composable fun Above(v: CoffeeView, today: LocalDate?)
    /** At the bottom of a coffee's small tile. */
    @Composable fun Small(v: CoffeeView, modifier: Modifier)
    /** What a coffee tastes of. With its words on a [large] card. */
    @Composable fun Tastes(words: List<String>, large: Boolean, modifier: Modifier)
    /** How a brew was. Null: it's still to be rated. */
    @Composable fun Rated(r: Rating?, tastes: List<String>, modifier: Modifier)
    /** Where there's nothing, and for a coffee that's finished, [card]: then it's on a card. */
    @Composable fun Empty(card: Boolean, modifier: Modifier)
    /** In the middle while something is weighed, heated or poured. */
    @Composable fun Live(s: Scene, modifier: Modifier)
    /** For the five steps of a brew, [now] being the one that's on, and for the three of a tea. */
    fun steps(now: Step): List<Painter>
    val tea: List<Painter>
}

/** What goes on right now. [value]: the reading, [full]: how far it is, up to 1. */
data class Scene(val what: What, val value: Double, val full: Float, /** It's where it should be. */ val there: Boolean = full >= 1f, val tastes: List<String> = emptyList()) {
    enum class What { Beans, Concentrate, Distilled, Heat, Ground, Pour, Scale, Leaves, Water, Steep }
}
private fun part(x: Double, of: Double) = if (of > 0) (max(0.0, x) / of).coerceAtMost(1.0).toFloat() else 0f
fun Brew.scene(f: Face, tastes: List<String>): Scene? { val r = f.rings.firstOrNull() ?: return null; val v = r.value
    return when (step) {
        Step.Beans, Step.Purge -> Scene(Scene.What.Beans, v, if (tared) part(v, 15.0) else 0f, false)
        Step.Concentrate -> Scene(Scene.What.Concentrate, v, if (tared) part(v, r.next) else 0f)
        Step.Distilled -> Scene(Scene.What.Distilled, v, part(v, r.next))
        Step.Heat -> Scene(Scene.What.Heat, v, part(v, target.toDouble()), probe && kettle.now != null && kettle.state(target) == Heat.Ready)
        Step.Ground -> Scene(Scene.What.Ground, v, if (tared) part(v, (dose ?: 0) / 10.0) else 0f, tared && dose.let { it != null && v * 10 >= it - 5 })
        Step.Pour -> { val all = profile.pours.lastOrNull()?.let { it.times * pourDose / 10.0 } ?: 0.0; Scene(Scene.What.Pour, v, part(v, all), track?.phase == Phase.Running && all > 0 && v >= all - 2, tastes) }
        else -> null
    }
}
