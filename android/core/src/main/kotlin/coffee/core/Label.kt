package coffee.core

import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** A line of text the camera sees, and where. */
data class Seen(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float) { val height get() = bottom - top }
enum class Info { Name, Date, Weight, Taste, Process, Country, Region, Farm, Variety, Altitude, Harvest, Roaster, RoastedFor, Score, Decaf }
/** [value]: a date as 2026-12-14, a weight in grams, otherwise text. */
data class Hit(val info: Info, val value: String, val at: Seen)

/** What an opened web page shows. [brand] is who made it, if the page says so. */
data class Site(val title: String, val name: String = "", val brand: String = "", val about: String = "", val lines: List<Seen> = emptyList(), val host: String = "", val category: String = "")

/** Lowercase without accents: "Nariño" and "NARINO" are the same. */
fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('ł', 'l').replace('Ł', 'L').replace('’', '\'').lowercase()

/** Works out what the lines on a coffee bag mean, with word lists and patterns. What it can't tell stays blank. */
class Label(private val today: LocalDate, names: List<String> = emptyList(), roasters: List<String> = emptyList()) {
    private val names = names.map { it to words(it).toSet() }.filter { it.second.size > 1 }
    private val roasters = roasters.filter { it.isNotBlank() }.associateBy { plain(it) }

    fun read(lines: List<Seen>): List<Hit> {
        val hits = mutableListOf<Hit>(); val used = mutableSetOf<Seen>()
        fun add(i: Info, v: String, l: Seen) { if (v.isNotBlank() && hits.none { it.info == i }) hits += Hit(i, v, l) }
        // "Region: Huila", or "REGION" with the value beside or below it
        for (l in lines) {
            val m = LABEL.find(plain(l.text)) ?: continue; val info = LABELS.getValue(m.groupValues[1]); val rest = l.text.drop(m.range.last + 1).trim(' ', ':', '-', '–', '|', '.')
                .replace(Regex("^\\([^)]*\\)[\\s:]*"), "") // "Score (SCA)"
            val colon = m.groupValues[2].isNotBlank()
            // "Roast: Omni" isn't a date
            if (info == Info.Date) FOR[plain(rest.substringBefore('(')).trim()]?.let { add(Info.RoastedFor, it, l); used += l }
            if (rest.isEmpty()) { val v = beside(l, lines) ?: continue; used += l
                // taste words often stand below each other
                val more = if (info == Info.Taste) lines.drop(lines.indexOf(v) + 1).takeWhile { val w = words(it.text); w.size in 1..3 && w.any(::flavour) } else emptyList()
                // below a bare heading may stand another heading: only a process that's known counts
                if (info == Info.Process && process(v.text) == null) continue
                value(info, (listOf(v) + more).joinToString { it.text })?.let { add(info, it, v); used += v; used += more } }
            else if (colon || rest.split(' ').size <= 4 && value(info, rest) != null && info in LISTED) { value(info, rest)?.let { add(info, it, l); used += l } }
        }
        for (l in lines) if (words(l.text).size <= 6) country(l.text)?.let { add(Info.Country, it, l) }
        for (l in lines) if (l !in used) {
            val p = plain(l.text); val n = words(l.text).size
            date(l.text)?.takeIf { !BEST_BEFORE.containsMatchIn(p) }?.let { add(Info.Date, "$it", l); used += l }
            weight(l.text)?.let { add(Info.Weight, "$it", l); used += l }
            altitude(l.text)?.let { add(Info.Altitude, it, l); used += l }
            score(l.text)?.let { add(Info.Score, it, l); used += l }
            if (DECAF.containsMatchIn(p)) add(Info.Decaf, "Decaf", l)
            FOR[p.trim()]?.let { add(Info.RoastedFor, it, l); used += l }
            roasters[p.trim()]?.let { add(Info.Roaster, it, l); used += l } ?: if (n <= 5 && ROASTER.containsMatchIn(p)) { add(Info.Roaster, tidy(l.text), l); used += l } else Unit
            if (taste(l.text)) { add(Info.Taste, tidyList(l.text), l); used += l }
            if (n <= 6) { process(l.text)?.let { add(Info.Process, it, l) }; varieties(l.text)?.let { add(Info.Variety, it, l) } }
        }
        if (hits.none { it.info == Info.Name }) name(lines, used, hits)?.let { add(Info.Name, it.first, it.second) }
        return hits
    }

    private fun beside(l: Seen, all: List<Seen>): Seen? {
        fun heading(x: Seen): Boolean { val p = plain(x.text).replace(Regex("\\s*\\([^)]*\\)\\s*:?$"), "").trim(); return LABEL.find(p)?.value?.length == p.length }
        val heads = all.filter(::heading); val free = all.filter { it !== l && it !in heads }
        // in a row of columns a value belongs to the heading above it, not to the one on its left
        fun owned(v: Seen) = heads.any { it !== l && minOf(it.right, v.right) > maxOf(it.left, v.left) && abs(v.top - it.bottom) < v.height * .7f }
        return free.filter { it.left >= l.right - l.height && it.left - l.right < l.height * 12 && minOf(it.bottom, l.bottom) - maxOf(it.top, l.top) > .5f * minOf(it.height, l.height) && !owned(it) }.minByOrNull { it.left }
            ?: free.filter { it.top >= l.bottom - l.height * .5f && it.top - l.bottom < l.height * 1.8f && minOf(it.right, l.right) > maxOf(it.left, l.left) }
                // in columns the value starts where its heading does
                .let { c -> val row = c.minOfOrNull { it.top } ?: return null; c.filter { it.top < row + it.height * .5f }.minByOrNull { abs(it.left - l.left) } }
    }
    private fun value(i: Info, all: String): String? = fact(i, all.split(Regex("(?<=[a-z)])\\.\\s")).first())?.takeIf { it.isNotBlank() && it.length <= if (i == Info.Taste) 90 else 60 }
    private fun fact(i: Info, s: String): String? = when (i) {
        Info.Date -> date(s)?.toString(); Info.Weight -> weight(s)?.toString(); Info.Altitude -> altitude(s) ?: s.trim().takeIf { t -> t.count(Char::isDigit) >= 3 }
        Info.Country -> country(s); Info.Region -> s.split(',').filter { country(it) == null }.joinToString(",").let(::tidy)
        Info.Process -> process(s) ?: tidy(s); Info.Variety -> varieties(s) ?: tidyList(s); Info.Taste -> tidyList(s)
        Info.Score -> points(s); Info.RoastedFor -> FOR[plain(s).trim()]; else -> tidy(s)
    }

    /** The largest text that isn't something else. A coffee from the library is recognised wherever its words stand. */
    private fun name(lines: List<Seen>, used: Set<Seen>, hits: List<Hit>): Pair<String, Seen>? {
        val every = lines.flatMap { words(it.text) }.toSet()
        names.filter { every.containsAll(it.second) }.maxByOrNull { it.second.size }?.let { (n, w) -> lines.maxByOrNull { l -> words(l.text).count { it in w } }?.let { return n to it } }
        val taste = hits.find { it.info == Info.Taste }?.at
        val free = lines.filter { it !in used && it != taste && it.text.count(Char::isLetter) >= 3 && words(it.text).size <= 7 && !NOISE.containsMatchIn(plain(it.text)) }
        val top = free.maxByOrNull { it.height } ?: return null
        // a name often runs over two lines of the same size
        val near = free.filter { it.height > top.height * .8f && minOf(abs(it.top - top.bottom), abs(top.top - it.bottom)) < top.height * .7f && minOf(it.right, top.right) > maxOf(it.left, top.left) }
        val all = (near + top).distinct().sortedBy { it.top }.take(3)
        return tidy(all.joinToString(" ") { it.text }) to Seen(top.text, all.minOf { it.left }, all.minOf { it.top }, all.maxOf { it.right }, all.maxOf { it.bottom })
    }

    /** A shop's page. Its title is the name, and who made it is the roaster. A page knows no roast date, and its weights are all sizes on offer. */
    fun site(page: Site): List<Hit> { val s = page.copy(title = page.title.replace('\u00a0', ' '), about = page.about.replace('\u00a0', ' '))
        val lines = s.lines.flatMap { l -> INLINE.split(l.text).filter { it.isNotBlank() }.map { l.copy(text = it.trim()) } }
        val at = lines.filter { l -> l.text.isNotBlank() && plain(s.title).contains(plain(l.text)) }.maxByOrNull { it.height } ?: Seen(s.title, 0f, 0f, 0f, 0f)
        val hits = read(lines.filter { it.text.length < 200 }).filter { it.info != Info.Name && it.info != Info.Date && it.info != Info.Weight && it.info != Info.Roaster && it.info != Info.Decaf }.toMutableList()
        fun add(i: Info, v: String?, l: Seen = at) { if (!v.isNullOrBlank() && hits.none { it.info == i }) hits += Hit(i, v, l) }
        // what the title says is surer than what stands somewhere on the page
        country(s.title)?.let { c -> hits.removeAll { it.info == Info.Country }; add(Info.Country, c) }
        process(s.title)?.let { p -> val h = hits.find { it.info == Info.Process }; if (h == null) add(Info.Process, p) }
        val by = s.brand.ifBlank { shop(s) }.replace(Regex("(?i)\\s*(online)?\\s*(shop|store|sklep)$"), ""); add(Info.Roaster, by.takeIf { it.length in 2..40 }?.let(::tidy)); add(Info.Weight, (weight(s.title) ?: lines.filter { ONLY_WEIGHT.matches(it.text.trim()) }.mapNotNull { weight(it.text) }.distinct().singleOrNull())?.toString())
        if (hits.none { it.info == Info.RoastedFor }) add(Info.RoastedFor, words(s.title + " " + s.category).let { w -> val f = w.any { it == "filter" || it == "filtr" || it.startsWith("przelew") }; val e = "espresso" in w; if (f && e || "omni" in w) "Filter and espresso" else if (f) "Filter" else if (e) "Espresso" else null })
        if (DECAF.containsMatchIn(plain(s.title))) add(Info.Decaf, "Decaf")
        val text = listOf(s.about) + lines.map { it.text }
        // the one that names most
        text.mapNotNull { t -> OF.find(t)?.groupValues?.get(1)?.split(CLAUSE)?.first()?.takeIf { x -> words(x).any(::flavour) && x.length <= 90 }?.let { t to it } }.maxByOrNull { (_, x) -> words(x).count(::flavour) }?.let { (t, x) -> add(Info.Taste, tidyList(x), lines.find { it.text == t } ?: at) }
        if (hits.none { it.info == Info.Country }) text.firstNotNullOfOrNull { t -> country(t)?.let { c -> add(Info.Country, c, lines.find { it.text == t } ?: at) } }
        if (hits.none { it.info == Info.Process }) add(Info.Process, process(s.about))
        val name = s.title.split(Regex("\\s+[|–—•-]\\s+|\\s*\\|\\s*")).filter { x -> x.isNotBlank() && listOf(s.name, s.brand).none { b -> b.isNotBlank() && plain(b).let { plain(x) == it || plain(x) in it } } && !Regex("^\\d[\\w-]*$").matches(x.trim()) }.maxByOrNull { x -> words(x).size * (if (country(x) != null) 3 else 1) } ?: s.title
        add(Info.Name, clean(name, s.brand)); return hits
    }
    /** Long shop names carry more than the roaster's name: the part that's also in the address is it. */
    private fun shop(s: Site): String { val w = s.name.split(' ').filter { it.isNotBlank() }; val host = plain(s.host).removePrefix("www.").substringBefore('.').filter { it.isLetterOrDigit() }
        if (w.size < 4) return s.name; for (i in w.indices) for (j in w.size downTo i + 1) if (w.subList(i, j).joinToString("") { plain(it).filter(Char::isLetterOrDigit) } == host) return w.subList(i, j).joinToString(" ")
        return s.name.replace(Regex("(?i)^palarnia( kawy)?\\s+"), "") }
    /** Without the weight, the brand and words like "coffee beans". */
    private fun clean(s: String, brand: String): String {
        var t = s.replace(Regex("(?i)\\b\\d+(?:[.,]\\d+)?\\s?(?:g|gr|kg|oz|grams?)\\b"), " "); if (brand.isNotBlank()) t = t.replace(Regex("(?i)^\\s*" + Regex.escape(brand) + "\\b"), " ")
        t = t.replace(Regex("(?i)\\b(coffee beans|whole beans?|whole coffee beans|specialty coffee|kawa ziarnista|^kawa|kaffeebohnen|filter coffee|for filter|filter roast|espresso roast|filter|espresso|omniroast|przelew)\\b"), " ").replace(Regex("\\(\\s*\\)"), " ").replace(Regex("\\s+"), " ")
        return tidy(t.trim(' ', ',', '-', '–', '|')).ifBlank { s.trim() }
    }

    fun date(s: String): LocalDate? {
        val t = digits(plain(s)); val found = mutableListOf<LocalDate>()
        fun add(y: Int, m: Int, d: Int) { runCatching { LocalDate.of(if (y < 100) 2000 + y else y, m, d) }.getOrNull()?.let { if (it <= today && it > today.minusYears(2)) found += it } }
        Regex("\\b(20\\d\\d)[./ -](\\d{1,2})[./ -](\\d{1,2})\\b").find(t)?.destructured?.let { (y, m, d) -> add(y.toInt(), m.toInt(), d.toInt()) }
        if (found.isEmpty()) Regex("\\b(\\d{1,2}) ?([./-]) ?(\\d{1,2}) ?\\2 ?(20\\d\\d|\\d\\d)\\b").find(t)?.destructured?.let { (a, _, b, y) -> add(y.toInt(), b.toInt(), a.toInt()); add(y.toInt(), a.toInt(), b.toInt()) }
        if (found.isEmpty()) Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?[ ./-]*([a-z]{3,12})[ .,/'-]*(20\\d\\d|\\d\\d)\\b").find(t)?.destructured?.let { (d, m, y) -> month(m)?.let { add(y.toInt(), it, d.toInt()) } }
        if (found.isEmpty()) Regex("\\b([a-z]{3,12})[ ./-]*(\\d{1,2})(?:st|nd|rd|th)?[ .,/'-]+(20\\d\\d|\\d\\d)\\b").find(t)?.destructured?.let { (m, d, y) -> month(m)?.let { add(y.toInt(), it, d.toInt()) } }
        // 03/12: day first, unless that makes the coffee more than three months old and the other way doesn't
        return found.firstOrNull { it > today.minusMonths(3) } ?: found.firstOrNull()
    }
    fun weight(s: String): Int? {
        val t = digits(plain(s)); if (DOSE.containsMatchIn(t)) return null
        val g = Regex("(?<![\\d.,/])(\\d{2,4}) ?(?:g|gr|gram|grams|gramm)\\b(?! ?/ ?(?:l|kg|1|cup))").findAll(t).map { it.groupValues[1].toInt() }.filter { it in 50..3000 }.maxOrNull()
        val kg = Regex("(?<![\\d.,/])(\\d(?:[.,]\\d{1,3})?) ?kg\\b").find(t)?.let { (it.groupValues[1].replace(',', '.').toDouble() * 1000).roundToInt() }
        val oz = Regex("(?<![\\d.,/])(\\d{1,2}(?:[.,]\\d)?) ?oz\\b").find(t)?.let { val o = it.groupValues[1].replace(',', '.').toDouble(); if (o == 12.0) 340 else (o * 28.35).roundToInt() }
        return g ?: kg?.takeIf { it in 50..3000 } ?: oz?.takeIf { it in 50..3000 }
    }
    fun altitude(s: String): String? = Regex("(\\d[ .,']?\\d{3})(?: ?(?:-|–|—|to|~) ?(\\d[ .,']?\\d{3}))? ?(?:m\\b|masl|m\\.|meters|metres|mnpm|msnm|mamsl)").find(digits(plain(s)))?.let { m ->
        val n = m.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.filter(Char::isDigit).toInt() }; if (n.all { it in 400..3000 }) n.joinToString("–") { "%,d".format(java.util.Locale.US, it) } + " m" else null }

    /** 86.75, with something beside it that says what it is. Shops also give points to their customers. */
    fun score(s: String): String? { val p = digits(plain(s)); return if (Regex("\\bq[- ]?score|\\bsca\\b|cup(ping)? score").containsMatchIn(p)) points(p) else null }
    private fun country(s: String): String? { val p = plain(s); return COUNTRIES.filter { has(p, it.key) }.minByOrNull { p.indexOf(it.key) }?.value }
    private fun flavour(w: String) = w in FLAVOURS || w.removeSuffix("s") in FLAVOURS || w.removeSuffix("ies") + "y" in FLAVOURS || w.length > 4 && w.dropLast(if (w.last() in "aeioy") 1 else 0) in POLISH
    private fun process(s: String): String? { val p = plain(s); return PROCESSES.firstOrNull { has(p, it.first) }?.second }
    private fun varieties(s: String): String? { val p = plain(s).replace(Regex("\\b(sl|k|f)[- ](?=\\d)"), "$1"); val all = PLAIN.filter { has(p, it.first) }; return all.filter { v -> all.none { it !== v && it.first.contains(v.first) } }.sortedBy { p.indexOf(it.first) }.joinToString { it.second }.ifEmpty { null } }
    /** Two flavours or more, and little else. */
    private fun taste(s: String): Boolean { val w = words(s); val n = w.count(::flavour); return n >= 2 && n * 2 >= w.size }

    companion object {
        /** The number in a score, if it can be one. */
        fun points(s: String) = Regex("(?<![\\d.,/-])(\\d\\d(?:[.,]\\d{1,2})?)(?![\\d%])").findAll(s).map { it.groupValues[1].replace(',', '.') }.firstOrNull { it.toDouble() in 75.0..99.9 }
        fun words(s: String) = plain(s).split(Regex("[^a-z0-9']+")).filter { it.isNotEmpty() }
        private fun has(p: String, w: String): Boolean { var i = p.indexOf(w); while (i >= 0) { if ((i == 0 || !p[i - 1].isLetterOrDigit()) && (i + w.length == p.length || !p[i + w.length].isLetterOrDigit())) return true; i = p.indexOf(w, i + 1) }; return false }
        /** The camera likes to read 0 as the letter O. */
        private fun digits(s: String) = s.replace(Regex("(?<=\\d)o(?=[\\do]|g\\b| ?g\\b|\\.|/|-|$)"), "0").replace(Regex("(?<=[\\d./-])[il](?=\\d)"), "1")
        private fun month(s: String) = MONTHS.indexOfFirst { l -> l.any { s.startsWith(it) } }.takeIf { it >= 0 }?.plus(1)

        /** "KENYA KIAMBU AA" becomes "Kenya Kiambu AA". Mixed case stays as it is. */
        fun tidy(s: String): String { val t = s.trim(' ', ',', '.', ':', '-', '–', '|', '•', '·', '*').replace(Regex("\\s+"), " ")
            if (t.any { it.isLowerCase() }) return t
            return t.split(' ').joinToString(" ") { w -> if (w.length <= 2 || w.any(Char::isDigit) || w in KEEP) w else w.split('-').joinToString("-") { it.lowercase().replaceFirstChar(Char::uppercase) } }
        }
        fun tidyList(s: String): String = s.replace(Regex("(?i)^.*\\b(?:resembles|reminds of|reminiscent of|notes of|flavou?rs of|tastes like)\\s+"), "").replace(Regex("(?i),?\\s+(?:w tym|including)\\s+"), ", ").split(Regex("\\s*[,•·|/+&;]\\s*(?:(?:and|und|oraz|i)\\s+)?|\\s+[-–]\\s+|\\s+(?:and|und|oraz|i)\\s+")).map { tidy(it).lowercase().let { w -> if (VARIETIES.any { v -> plain(v) == plain(w) }) VARIETIES.first { v -> plain(v) == plain(w) } else w } }.filter { it.isNotBlank() }.joinToString().replaceFirstChar(Char::uppercase)

        private val KEEP = setOf("AAA", "PB", "SHB", "SHG", "MCM", "MAR")
        private val LABELS = listOf(
            Info.Date to "roast date,roasted on,date of roast,date roasted,roasted,roast,rostdatum,rostung,gerostet am,gerostet,data palenia,palona,palone,palono,wypalono,wypalona", Info.Weight to "net weight,net wt,weight,netto,waga,waga netto,inhalt",
            Info.Taste to "tasting notes,taste notes,flavour notes,flavor notes,cup notes,notes,tastes like,taste,flavours,flavors,flavour,flavor,cup profile,we taste,profil,profil smakowy,nuty smakowe,profil sensoryczny,nuty,smak,geschmack,aromen",
            Info.Process to "processing,process,processed,processing method,obrobka,metoda obrobki,aufbereitung,proceso", Info.Country to "country,country of origin,origin,kraj,kraj pochodzenia,pochodzenie,herkunft,land,ursprung", Info.Region to "region,location,area,province,rejon,departamento",
            Info.Farm to "farm,producer,producers,station,washing station,wet mill,mill,estate,finca,cooperative,farmer,grower,farma,plantacja,producent,produzent,farm / station", Info.Score to "q score,q-score,cupping score,sca score,cup score,score,sca,punktacja sca,punktacja,ocena sca", Info.Variety to "variety,varieties,varietal,varietals,cultivar,odmiana botaniczna,odmiana,odmiany,varietat,varietaten,sorte,variedad",
            Info.Altitude to "altitude,elevation,growing altitude,wysokosc,wysokosc uprawy,hohe,anbauhohe,altura", Info.Harvest to "harvest,crop,crop year,harvested,zbiory,zbior,ernte,cosecha", Info.Roaster to "roaster,roasted by,palarnia,rosterei", Info.RoastedFor to "roast profile,roast type,roasted for,roast for,brew method,best for",
        ).flatMap { (i, l) -> l.split(',').map { it to i } }.toMap()
        private val LABEL = Regex("^\\W*(" + LABELS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![a-z])\\s*([:|–-]?)")
        /** Several facts in one paragraph. */
        private val INLINE = Regex("(?i)(?<=[\\s.,;|•·])(?=(?:" + LABELS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")\\s*:)|\\n")
        private val CLAUSE = Regex("(?i),?\\s+(?:które|który|która|which|that|die|der)\\s")
        private val ONLY_WEIGHT = Regex("(?i)\\d+(?:[.,]\\d+)? ?(?:g|kg)")
        private val OF = Regex("(?i)(?:(?:notes?|hints?|flavou?rs?|tastes?|aromas?|reminds) of|nutami|nuty|aromen von) ([^.;!\\n]+)")
        /** Without a colon only these count, "Farm fresh" isn't a farm. */
        private val LISTED = setOf(Info.Score, Info.Date, Info.Weight, Info.Process, Info.Country, Info.Altitude, Info.Variety, Info.Region, Info.RoastedFor)
        private val BEST_BEFORE = Regex("best before|best by|\\bbb\\b|\\bbbe\\b|expir|use by|najlepiej|termin|spozyc|mindestens|haltbar|mhd|harvest|crop")
        private val DOSE = Regex("ratio|dose|brew|water|recipe|\\bper\\b|przepis|woda|wasser|espresso out|\\bin\\b.*\\bout\\b|\\d ?ml")
        private val NOISE = Regex("whole bean|wholebean|ground coffee|specialty|speciality|single origin|arabica|www|\\.com|\\.pl|\\.eu|@|coffee beans|kawa ziarnista|net w|roasted in|store in|best before|ganze bohn|^coffee$|^kawa$|^kaffee$|^cafe$|filter|espresso|fresh|instagram|recycl|\\d{6,}")
        private val ROASTER = Regex("roaster|roastery|roasting co|palarni|rosterei|torrefa|tostador|branderij|kafferosteri|risteri|brenneri")
        private val DECAF = Regex("\\bdecaf|decaffeinat|bezkofein|entkoffein|descafein|koffeinfrei")
        private val FOR = (listOf("filter", "filter roast", "for filter", "filter coffee", "roasted for filter", "przelew", "filterrostung", "filter brew").map { it to "Filter" } + listOf("espresso", "espresso roast", "for espresso", "roasted for espresso", "espressorostung").map { it to "Espresso" } + listOf("omni", "omni roast", "omniroast", "filter & espresso", "espresso & filter", "filter + espresso", "filter / espresso", "filter and espresso").map { it to "Filter and espresso" }).toMap()
        private val MONTHS = listOf("jan,sty", "feb,lut", "mar,marz", "apr,kwi", "may,maj,mai", "jun,cze", "jul,lip", "aug,sie", "sep,wrz", "oct,okt,paz", "nov,lis", "dec,dez,gru").map { it.split(',') }
        // the longer ones first: "anaerobic natural" before "natural"
        private val PROCESSES = listOf("carbonic maceration" to "Carbonic maceration", "anaerobic natural" to "Anaerobic natural", "natural anaerobic" to "Anaerobic natural", "anaerobic washed" to "Anaerobic washed", "washed anaerobic" to "Anaerobic washed", "anaerobic honey" to "Anaerobic honey", "thermal shock" to "Thermal shock", "co-ferment" to "Co-fermented", "co-fermented" to "Co-fermented", "cofermented" to "Co-fermented",
            "extended fermentation" to "Extended fermentation", "lactic fermentation" to "Lactic fermentation", "koji" to "Koji", "wet hulled" to "Wet hulled", "wet-hulled" to "Wet hulled", "giling basah" to "Wet hulled", "pulped natural" to "Pulped natural", "yellow honey" to "Yellow honey", "red honey" to "Red honey", "black honey" to "Black honey", "white honey" to "White honey", "semi-washed" to "Semi-washed", "semi washed" to "Semi-washed", "fully washed" to "Washed", "double washed" to "Double washed",
            "anaerobic" to "Anaerobic", "anaerobowa" to "Anaerobic", "washed" to "Washed", "lavado" to "Washed", "gewaschen" to "Washed", "myta" to "Washed", "mokra" to "Washed", "natural" to "Natural", "naturalna" to "Natural", "sucha" to "Natural", "naturlich" to "Natural", "honey" to "Honey")
        private val COUNTRIES = ("Ethiopia:etiopia,athiopien;Kenya:kenia;Rwanda:ruanda;Burundi;Uganda;Tanzania:tansania;Malawi;Zambia;Congo:drc,dr congo;Yemen:jemen;Colombia:kolumbia,kolumbien;Brazil:brasil,brazylia,brasilien;Peru;Ecuador:ekwador;Bolivia:boliwia,bolivien;Costa Rica:kostaryka;Panama;Guatemala:gwatemala;Honduras;El Salvador:salwador;Nicaragua:nikaragua;Mexico:meksyk,mexiko;Jamaica:jamajka;" +
            "Dominican Republic;Cuba:kuba;Haiti;Indonesia:indonezja,indonesien;Papua New Guinea:papua;India:indie,indien;Vietnam:wietnam;China:chiny,yunnan;Thailand:tajlandia;Myanmar;Laos;East Timor:timor-leste;Philippines;Nepal;Taiwan;Hawaii:hawaje;Venezuela;Cameroon;Madagascar").split(';').flatMap { c -> val n = c.substringBefore(':'); (listOf(plain(n)) + c.substringAfter(':', "").split(',').filter { it.isNotEmpty() }).map { it to n } }.toMap()
        private val VARIETIES = "Pink Bourbon,Red Bourbon,Yellow Bourbon,Orange Bourbon,Bourbon Pointu,Bourbon,Sidra,Gesha,Geisha,Typica,Caturra,Yellow Caturra,Catuai,Red Catuai,Yellow Catuai,Castillo,Colombia F6,Tabi,Chiroso,Wush Wush,SL28,SL34,SL14,SL9,Ruiru 11,Batian,K7,Heirloom,74110,74112,74158,Kurume,Dega,Wolisho,Mokka,Mundo Novo,Pacamara,Maragogype,Pacas,Catimor,Sarchimor,Lempira,IHCAFE 90,Parainema,Marsellesa,Obata,Arara,Java,Jember,Villa Sarchi,Mibirizi,Jackson,Laurina,Papayo,Ombligon,Eugenioides,Starmaya,Centroamericano".split(',')
        private val PLAIN = VARIETIES.map { plain(it) to it }
        /** Without the last vowel, so "malina" and "maliny" are both found. */
        private val POLISH = ("truskawk malin porzeczk porzeczek czekolad karmel orzech wisni wisien sliwk jablk gruszk brzoskwini morel cytryn pomarancz limonk grejpfrut herbat jasmin wanili migdal kakao toff rodzynk zurawin winogron jagod borowk jezyn nektarynk mandarynk agrest marakuj liczi ananas melon arbuz fig daktyl nugat pralin krowk bergamotk hibiskus rabarbar melas kwiat kwiatow owoc owocow cytrusow orzechow miod miodow cukier wino").split(' ').toSet()
        private val FLAVOURS = ("apple apricot banana bergamot berry blackberry blackcurrant blueberry blossom brownie butter butterscotch cacao cantaloupe caramel cardamom cassis cedar cherry chocolate cinnamon citrus clementine clove cocoa coconut cola cookie cranberry cream currant date elderflower fig floral flower fudge gooseberry grape grapefruit guava hazelnut hibiscus honey honeydew jam jasmine juicy kiwi lavender lemon lemongrass lime liquorice lychee macadamia malt mandarin mango maple marmalade marzipan melon milk molasses nectarine nougat nut nutmeg orange panela papaya passionfruit passion peach peanut pear pecan pepper pineapple plum pomegranate praline prune raisin raspberry redcurrant rhubarb rose rum strawberry sugar syrup tangerine tea toffee tropical truffle vanilla violet walnut watermelon wine yuzu almond " +
            "truskawka malina porzeczka czekolada karmel orzech jagoda wisnia sliwka jablko gruszka brzoskwinia morela cytryna pomarancza limonka grejpfrut miod herbata jasmin wanilia migdal kakao toffi cukier rodzynka zurawina winogrono " +
            "erdbeere himbeere kirsche johannisbeere schokolade karamell haselnuss mandel apfel birne pfirsich aprikose zitrone limette honig schwarztee vanille pflaume traube").split(' ').toSet()
    }
}

/** Reads frame after frame. A value counts once it was read a few times, so a single misreading doesn't. */
class LabelReader(private val label: Label) {
    private val votes = mutableMapOf<Info, MutableMap<String, Int>>(); private val spelled = mutableMapOf<String, String>(); private val fixed = mutableMapOf<Info, String>(); private var age = mapOf<Info, Int>()
    /** What's certain so far. */
    var found = emptyMap<Info, String>(); private set
    /** What's on the picture right now; it stays a moment when a frame misses it. */
    var showing = emptyList<Hit>(); private set
    private fun key(i: Info, v: String) = "$i " + if (i in TEXT) Label.words(v).joinToString(" ") else v

    fun frame(lines: List<Seen>) {
        val hits = label.read(lines)
        for (h in hits) {
            // on the back of the bag the largest text is something else
            if (h.info == Info.Name && (h.info in found || lines.size < 3)) continue
            val k = key(h.info, h.value); spelled.getOrPut(k) { h.value }; votes.getOrPut(h.info) { mutableMapOf() }.merge(k, 1, Int::plus)
        }
        found = Info.entries.mapNotNull { i -> (fixed[i] ?: votes[i]?.maxByOrNull { it.value }?.takeIf { it.value >= if (i == Info.Name) 5 else 3 }?.let { spelled.getValue(it.key) })?.let { i to it } }.toMap()
        val now = hits.filter { it.info != Info.Name || found[Info.Name].let { n -> n == null || key(Info.Name, n) == key(Info.Name, it.value) } }
        val old = showing.filter { o -> now.none { it.info == o.info } && (age[o.info] ?: 0) < 3 }
        age = old.associate { it.info to (age[it.info] ?: 0) + 1 }; showing = now + old
    }
    /** Tapped on the picture and said what it is. */
    fun fix(i: Info, text: String) { val v = if (i == Info.Taste || i == Info.Variety) Label.tidyList(text) else (if (i == Info.Score) Label.points(text) else null) ?: Label.tidy(text); fixed[i] = v; found = found + (i to v) }
    private companion object { val TEXT = Info.entries.toSet() - setOf(Info.Date, Info.Weight) }
}
