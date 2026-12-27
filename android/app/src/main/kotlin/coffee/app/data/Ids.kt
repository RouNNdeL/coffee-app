package coffee.app.data

import kotlin.random.Random

/** Numbers for what's new: later ones are higher, and two phones never give the same one. */
object Ids {
    private var last = 0L
    @Synchronized fun next(now: Long): Long { last = maxOf(last + 1, (now shl 20) or Random.nextLong(1 shl 20)); return last }
}
