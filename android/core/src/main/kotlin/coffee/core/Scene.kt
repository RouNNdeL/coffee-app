package coffee.core

import kotlin.math.max

/** What goes on right now, for the looks that show it. [value]: the reading, [full]: how far it is, up to 1. */
data class Scene(val what: What, val value: Double, val full: Float, /** It's where it should be. */ val there: Boolean = full >= 1f) {
    enum class What { Beans, Concentrate, Distilled, Heat, Ground, Pour, Scale, Leaves, Water, Steep }
}
private fun part(x: Double, of: Double) = if (of > 0) (max(0.0, x) / of).coerceAtMost(1.0).toFloat() else 0f
/** Grams that look full where nothing says how much it should be: a usual dose, a pot of tea with its leaves, a large mug. */
private const val FULL_DOSE = 15.0; private const val FULL_LEAVES = 4.0; private const val FULL_POT = 250.0; private const val FULL_MUG = 300.0
/** This close is there: ground coffee in tenths of a gram, a pour in grams. */
private const val NEAR_GROUND = 5; private const val NEAR_POUR = 2

/** [f]: what the page shows of this brew. Null: there's nothing going on. */
fun Brew.scene(f: Face): Scene? { val r = f.rings.firstOrNull() ?: return null; val v = r.value
    return when (step) {
        Step.Beans, Step.Purge -> Scene(Scene.What.Beans, v, if (tared) part(v, FULL_DOSE) else 0f, false)
        Step.Concentrate -> Scene(Scene.What.Concentrate, v, if (tared) part(v, r.next) else 0f)
        Step.Distilled -> Scene(Scene.What.Distilled, v, part(v, r.next))
        Step.Heat -> Scene(Scene.What.Heat, v, part(v, target.toDouble()), probe && kettle.now != null && kettle.state(target) == Heat.Ready)
        Step.Ground -> Scene(Scene.What.Ground, v, if (tared) part(v, (dose ?: 0) / 10.0) else 0f, tared && dose.let { it != null && v * 10 >= it - NEAR_GROUND })
        Step.Pour -> { val all = profile.targets(pourDose).lastOrNull() ?: 0; Scene(Scene.What.Pour, v, part(v, all.toDouble()), track?.phase == Phase.Running && all > 0 && v >= all - NEAR_POUR) }
        Step.Start, Step.Done -> null
    }
}
/** The scale by itself, or the tea on it. [left]: seconds of it. */
fun Tea?.scene(value: Double, left: Double) = when (this?.step) {
    TeaStep.Leaves -> Scene(Scene.What.Leaves, value, part(value, FULL_LEAVES))
    TeaStep.Water -> Scene(Scene.What.Water, value, part(value, FULL_POT))
    TeaStep.Steep -> Scene(Scene.What.Steep, 0.0, 1f, left <= 0)
    null -> Scene(Scene.What.Scale, value, part(value, FULL_MUG), false)
}
