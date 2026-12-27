package coffee.app.brew

import coffee.core.Bag

/** There's one scale, and it does one thing at a time. A brew goes before anything else. */
class Bench(private val holder: BrewHolder, private val splitter: Splitter, private val tea: TeaHolder) {
    /** On to a brew of this coffee: a new one, or the one that runs. False: another one runs, or there's nothing to brew. */
    fun brew(coffee: Long): Boolean { if (!holder.open(coffee)) return false; splitter.stop(); tea.giveWay(); return true }
    /** False while a brew runs. */
    fun split(b: Bag): Boolean { if (holder.brew.value?.live == true) return false; tea.giveWay(); splitter.start(b); return true }
}
