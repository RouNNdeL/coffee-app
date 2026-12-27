package coffee.core

import kotlin.math.max
import kotlin.math.roundToInt

/** Third Wave Water: one 1-gallon packet in 500 g makes the concentrate. 500 g in 3,785 g of water is 100 %. */
object Water {
    private const val FULL = 3785.0 / 500 * 100
    const val STEP = 5
    val strengths = 20..200
    /** What a brew can be noted with. */
    val noted = 0..200
    /** In °C: what can be aimed for, and what the kettle can have had. */
    val targets = 80..100; val degrees = 20..100

    fun concentrate(totalG: Double, strength: Int): Double = totalG * strength / FULL
    fun strength(concentrateG: Double, totalG: Double): Int = if (totalG <= 0) 0 else (concentrateG / totalG * FULL).roundToInt()
    /** Too much concentrate raises the total, so the strength still comes out right. Too little leaves it: the brew needs that much. */
    fun total(needG: Double, concentrateG: Double, strength: Int): Double = max(needG, concentrateG * FULL / strength)
    /** What a brew needs in the kettle. */
    fun need(doseTenths: Int, profile: Profile, extraG: Int): Int =
        (doseTenths / 10.0 * (profile.pours.lastOrNull()?.times ?: 15.0)).roundToInt() + extraG
}
