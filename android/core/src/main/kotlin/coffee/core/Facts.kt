package coffee.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** What a coffee's facts can be. Whoever says it, the model, the camera or the keyboard, it ends up written the same way, in English. */
object Facts {
    /** "Kenya:kenia" is Kenya, also when it's written as kenia. */
    private fun list(s: String): Map<String, String> = s.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.flatMap { x -> val n = x.substringBefore(':'); (listOf(n) + x.substringAfter(':', "").split(',').filter { it.isNotBlank() }).map { code(it) to n } }.toMap()
    private val CODE = Regex("\\b(sl|k|f|t|n|s|bm|mg)[- .](?=\\d)")
    private fun code(s: String) = plain(s).replace(CODE, "$1").replace('-', ' ').replace(SPACES, " ").trim()
    internal fun has(p: String, w: String): Boolean { var i = p.indexOf(w); while (i >= 0) { if ((i == 0 || !p[i - 1].isLetterOrDigit()) && (i + w.length == p.length || !p[i + w.length].isLetterOrDigit())) return true; i = p.indexOf(w, i + 1) }; return false }

    private val COUNTRIES = list("Ethiopia:etiopia,athiopien,etiopien;Kenya:kenia;Rwanda:ruanda;Burundi;Uganda;Tanzania:tansania;Malawi;Zambia:sambia;Zimbabwe;Congo:drc,dr congo,democratic republic of the congo,kongo;Cameroon:kamerun;Madagascar:madagaskar;Yemen:jemen;" +
        "Colombia:kolumbia,kolumbien;Brazil:brasil,brazylia,brasilien;Peru;Ecuador:ekwador;Bolivia:boliwia,bolivien;Venezuela:wenezuela;Costa Rica:kostaryka;Panama;Guatemala:gwatemala;Honduras;El Salvador:salwador;Nicaragua:nikaragua;Mexico:meksyk,mexiko;Jamaica:jamajka,jamaika;Dominican Republic:dominikana,dominikanische republik;Cuba:kuba;Haiti;Puerto Rico:portoryko;Hawaii:hawaje;" +
        "Indonesia:indonezja,indonesien;Papua New Guinea:papua,png,papua nowa gwinea,papua neuguinea;India:indie,indien;Vietnam:wietnam;China:chiny;Thailand:tajlandia;Myanmar:birma,burma;Laos;East Timor:timor leste,timor wschodni;Philippines:filipiny,philippinen;Nepal;Taiwan:tajwan;Australia")
    // the longer ones first: "anaerobic natural" before "natural"
    private val PROCESSES = list("Carbonic maceration:maceracja weglowa,carbonic;Anaerobic natural:natural anaerobic,anaerobowa naturalna,naturalna anaerobowa;Anaerobic washed:washed anaerobic,anaerobowa myta,myta anaerobowa;Anaerobic honey:honey anaerobic;Thermal shock:szok termiczny;Co-fermented:co ferment,cofermented,co fermentation,infused;Extended fermentation:long fermentation,przedluzona fermentacja;" +
        "Lactic fermentation:lactic,fermentacja mlekowa;Yeast fermentation:yeast,yeast inoculated;Koji;Wet hulled:giling basah;Pulped natural;Yellow honey;Red honey;Black honey;White honey;Semi-washed;Double washed:double fermented,kenya process,kenyan washed;Anaerobic:anaerobowa,anaerobic fermentation,anaerob;Washed:fully washed,wet process,lavado,gewaschen,myta,mokra,plukana;Natural:naturalna,sucha,naturlich,dry process,sun dried,trocken;Honey:miodowa")
    private val VARIETIES = list("""Gesha:geisha;Green Tip Gesha:green tip geisha;Bourbon:burbon;Red Bourbon:czerwony bourbon;Yellow Bourbon:zolty bourbon;Orange Bourbon;Pink Bourbon:rozowy bourbon,bourbon rosado;Striped Bourbon:bourbon rayado;Bourbon Aji:aji;Laurina:bourbon pointu;Typica;Typica Mejorado:typica mejorada;Sidra:bourbon sidra;Caturra;Red Caturra;Yellow Caturra;Purple Caturra;Caturron;Catuai;Red Catuai;Yellow Catuai;Catucai;Red Catucai;Yellow Catucai
        Castillo;Colombia;Colombia F6:f6;Tabi;Cenicafé 1:cenicafe1;Chiroso:caturra chiroso;Papayo;Ombligon;Wush Wush;SL28;SL34;SL14;SL9;Ruiru 11;Batian;K7;KP423;N39;Kent;Bugishu;Nyasaland;Jackson;Mibirizi;BM139;BM71;RAB C15:rabc15;Pop3303
        Heirloom:ethiopian heirloom,landrace,landraces,ethiopian landrace,ethiopian landraces,heirlooms,indigenous heirloom;74110;74112;74140;74148;74158;74165;Kurume;Dega;Wolisho:welicho,walichu;Setami;Serto;Mikicho;Bishari;Gibirinna;Yemenia;Jaadi;Dawairi;Tuffahi;Udaini;Rume Sudan:sudan rume
        Mokka:moka,mocca;Java;Blue Mountain;Maragogype:maragogipe,elephant bean;Maracaturra;Pacas;Pacamara;Tekisic;Villa Sarchi;Venecia;Mundo Novo;Icatu;Yellow Icatu;Acaia;Topazio;Tupi;Arara;Obata;Paraiso;Catigua MG2;Aramosa;Garnica;Oro Azteca;Pache;Anacafe 14
        Catimor;Sarchimor;Lempira;IHCAFE 90;Parainema;Marsellesa;Costa Rica 95;T5175;T5296;T8667;Centroamericano:h1;Milenio;Mundo Maya;Casiopea;Evaluna;Starmaya;S795:selection 795;Sln 9:selection 9;Ateng;Sigararutang;Tim Tim:timtim,hibrido de timor,timor hybrid;Jember;Lini S;Eugenioides;Liberica;Excelsa;Robusta""")
    /** These are also places or everyday words. They only count where a variety is meant. */
    private val UNSURE = setOf("Colombia", "Java", "Blue Mountain", "Paraiso", "Bugishu", "Nyasaland", "Milenio", "Robusta", "Jackson", "Kent", "Jember", "Venecia")
    private val REGIONS = mapOf(
        "Ethiopia" to "Yirgacheffe:yirga cheffe,yirgachefe,irgacheffe;Sidama:sidamo;Guji;Gedeo;West Arsi:arsi;Bensa;Jimma:djimmah;Limu;Kaffa:kafa;Bench Maji;Harrar:harar;Lekempti:nekemte;Illubabor;Bale;Oromia", "Kenya" to "Nyeri;Kirinyaga;Kiambu;Murang'a:muranga;Embu;Meru;Machakos;Tharaka Nithi;Kericho;Nandi;Bungoma;Kisii;Nakuru;Thika",
        "Rwanda" to "Nyamasheke;Huye;Nyamagabe;Nyaruguru;Rutsiro;Karongi;Gakenke;Rulindo;Gicumbi;Ngoma;Lake Kivu;Western Province:prowincja zachodnia;Southern Province:prowincja poludniowa;Northern Province:prowincja polnocna;Eastern Province:prowincja wschodnia", "Burundi" to "Kayanza;Ngozi;Muyinga;Kirundo;Gitega;Muramvya;Bubanza;Karuzi", "Uganda" to "Mount Elgon:mt elgon,elgon;Rwenzori:ruwenzori;Sipi Falls:sipi;Bugisu;West Nile;Kasese", "Tanzania" to "Kilimanjaro;Arusha;Mbeya;Mbozi;Ngorongoro;Songwe;Ruvuma;Karatu;Kigoma", "Malawi" to "Misuku Hills:misuku;Viphya", "Zambia" to "Kasama;Northern Province", "Congo" to "South Kivu:kivu poludniowe,sud kivu;North Kivu:kivu polnocne,nord kivu;Kivu;Ituri", "Yemen" to "Haraz;Bani Matar;Ibb;Sana'a;Haymah;Dhamar",
        "Colombia" to "Huila;Nariño;Cauca;Tolima;Antioquia;Quindío;Risaralda;Caldas;Valle del Cauca;Norte de Santander;Santander;Cundinamarca;Boyacá;Sierra Nevada;Magdalena;Cesar;Meta;Caquetá", "Brazil" to "Sul de Minas;Cerrado Mineiro:cerrado;Mantiqueira de Minas:mantiqueira;Matas de Minas;Chapada de Minas;Campo das Vertentes;Minas Gerais;Mogiana;São Paulo;Espírito Santo;Caparaó;Chapada Diamantina;Bahia;Paraná;Rondônia", "Peru" to "Cajamarca;Jaén;San Ignacio;Cusco:cuzco;La Convención;Puno;San Martín;Amazonas;Junín;Chanchamayo;Satipo;Pasco;Ayacucho;Huánuco;Piura", "Ecuador" to "Loja;Pichincha;Zamora-Chinchipe;Imbabura;Carchi;Azuay;El Oro;Intag;Manabí;Galápagos", "Bolivia" to "Caranavi;Los Yungas:yungas;Samaipata;La Paz", "Venezuela" to "Táchira;Mérida;Trujillo",
        "Costa Rica" to "Tarrazú;Los Santos;West Valley:valle occidental;Central Valley:valle central;Tres Ríos;Chirripó;Brunca;Orosi;Turrialba;Guanacaste", "Panama" to "Boquete;Volcán;Renacimiento;Tierras Altas;Chiriquí", "Guatemala" to "Antigua;Huehuetenango;Atitlán;Acatenango;Cobán;Fraijanes;San Marcos;Nuevo Oriente;Chimaltenango;Quiché;Santa Rosa", "Honduras" to "Copán;Santa Bárbara;Marcala;La Paz;Intibucá;Ocotepeque;Lempira;Comayagua;El Paraíso;Opalaca;Montecillos;Agalta", "El Salvador" to "Santa Ana;Apaneca-Ilamatepec;Ahuachapán;Chalatenango;Alotepec-Metapán;Usulután;Tecapa-Chinameca;Cacahuatique", "Nicaragua" to "Jinotega;Matagalpa;Nueva Segovia;Dipilto;Estelí;Madriz", "Mexico" to "Chiapas;Oaxaca;Veracruz;Puebla;Guerrero;Nayarit;Hidalgo",
        "Jamaica" to "Blue Mountains:blue mountain", "Dominican Republic" to "Barahona;Jarabacoa;Cibao", "Cuba" to "Sierra Maestra", "Hawaii" to "Kona;Ka'u:kau;Maui", "Indonesia" to "Gayo;Aceh;Lintong;Mandheling:mandailing;Kerinci;Sumatra;West Java:jawa barat,java zachodnia;East Java;Java;Kintamani;Bali;Toraja;Sulawesi;Bajawa;Flores", "Papua New Guinea" to "Eastern Highlands;Western Highlands;Simbu:chimbu;Jiwaka;Morobe", "India" to "Chikmagalur:chikkamagaluru;Coorg:kodagu;Karnataka;Araku Valley:araku;Kerala;Tamil Nadu", "Vietnam" to "Da Lat:dalat;Lam Dong;Son La;Dak Lak;Gia Lai;Quang Tri", "China" to "Pu'er:puer;Baoshan;Menglian;Yunnan:junnan", "Thailand" to "Chiang Mai;Chiang Rai;Doi Chang;Nan;Mae Hong Son", "Myanmar" to "Ywangan;Pyin Oo Lwin;Shan", "Laos" to "Bolaven Plateau:bolaven", "East Timor" to "Ermera", "Philippines" to "Benguet;Bukidnon;Mount Apo", "Taiwan" to "Alishan;Nantou",
    ).mapValues { list(it.value) }
    private val ROASTS = list("Filter:filter roast,for filter,filter coffee,roasted for filter,przelew,filterrostung,filter brew,filtr;Espresso:espresso roast,for espresso,roasted for espresso,espressorostung;Filter and espresso:omni,omni roast,omniroast,espresso and filter")

    /** The countries as they're offered, with the code of their flag. Hawaii has none of its own. */
    private val PARTS = mapOf(
        "Africa and Yemen" to "Ethiopia:ET;Kenya:KE;Rwanda:RW;Burundi:BI;Uganda:UG;Tanzania:TZ;Malawi:MW;Zambia:ZM;Zimbabwe:ZW;Congo:CD;Cameroon:CM;Madagascar:MG;Yemen:YE",
        "South America" to "Colombia:CO;Brazil:BR;Peru:PE;Ecuador:EC;Bolivia:BO;Venezuela:VE",
        "Central America and Caribbean" to "Costa Rica:CR;Panama:PA;Guatemala:GT;Honduras:HN;El Salvador:SV;Nicaragua:NI;Mexico:MX;Jamaica:JM;Dominican Republic:DO;Cuba:CU;Haiti:HT;Puerto Rico:PR;Hawaii:US",
        "Asia and Pacific" to "Indonesia:ID;Papua New Guinea:PG;India:IN;Vietnam:VN;China:CN;Thailand:TH;Myanmar:MM;Laos:LA;East Timor:TL;Philippines:PH;Nepal:NP;Taiwan:TW;Australia:AU"
    ).mapValues { (_, v) -> v.split(';').map { it.substringBefore(':') to it.substringAfter(':') } }
    private val FAMILIES = mapOf(
        "Ethiopia, Sudan, Yemen" to "Heirloom;74110;74112;74140;74148;74158;74165;Kurume;Dega;Wolisho;Setami;Serto;Mikicho;Bishari;Gibirinna;Yemenia;Jaadi;Dawairi;Tuffahi;Udaini;Rume Sudan;Wush Wush",
        "Kenya and East Africa" to "SL28;SL34;SL14;SL9;Ruiru 11;Batian;K7;KP423;N39;Kent;Bugishu;Nyasaland;Jackson;Mibirizi;BM139;BM71;RAB C15;Pop3303",
        "Gesha and Typica" to "Gesha;Green Tip Gesha;Typica;Typica Mejorado;Sidra;Java;Blue Mountain;Maragogype;Mokka;Pache",
        "Bourbon and Caturra" to "Bourbon;Red Bourbon;Yellow Bourbon;Orange Bourbon;Pink Bourbon;Striped Bourbon;Bourbon Aji;Laurina;Caturra;Red Caturra;Yellow Caturra;Purple Caturra;Caturron;Catuai;Red Catuai;Yellow Catuai;Catucai;Red Catucai;Yellow Catucai",
        "Colombia" to "Castillo;Colombia;Colombia F6;Tabi;Cenicafé 1;Chiroso;Papayo;Ombligon",
        "Brazil" to "Mundo Novo;Icatu;Yellow Icatu;Acaia;Topazio;Tupi;Arara;Obata;Paraiso;Catigua MG2;Aramosa",
        "Central America" to "Pacas;Pacamara;Maracaturra;Tekisic;Villa Sarchi;Venecia;Garnica;Oro Azteca;Anacafe 14;Lempira;IHCAFE 90;Parainema;Marsellesa;Costa Rica 95;T5175;T5296;T8667;Centroamericano;Milenio;Mundo Maya;Casiopea;Evaluna;Starmaya;Catimor;Sarchimor",
        "Asia and other species" to "S795;Sln 9;Ateng;Sigararutang;Tim Tim;Jember;Lini S;Eugenioides;Liberica;Excelsa;Robusta"
    ).mapValues { it.value.split(';') }
    /** While typing: a part of the name, or how it starts in another language. "kol" finds Colombia. */
    fun finds(i: Info, name: String, typed: String): Boolean { val p = code(typed); if (p.isEmpty() || p in code(name)) return true
        val lists = when (i) { Info.Country -> listOf(COUNTRIES); Info.Process -> listOf(PROCESSES); Info.Variety -> listOf(VARIETIES); Info.RoastedFor -> listOf(ROASTS); Info.Region -> REGIONS.values; else -> emptyList() }
        return lists.any { l -> l.any { it.value == name && it.key.startsWith(p) } } }
    fun flag(country: String): String = PARTS.values.flatten().firstOrNull { it.first == country }?.second.orEmpty().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    /** What's on the list, in groups that belong together. No name: there's only one group. */
    fun groups(i: Info): Map<String, List<String>> = when (i) { Info.Country -> PARTS.mapValues { (_, v) -> v.map { it.first }.sorted() }; Info.Variety -> FAMILIES; else -> mapOf("" to options(i, "").orEmpty()) }

    val countries = COUNTRIES.values.distinct().sorted(); val processes = listOf("Washed", "Natural", "Honey") + (PROCESSES.values.distinct() - setOf("Washed", "Natural", "Honey")).sorted(); val varieties = VARIETIES.values.distinct().sortedWith(compareBy({ it[0].isDigit() }, { code(it) })); val roasts = listOf("Filter", "Espresso", "Filter and espresso")
    /** Without a country, those of all. */
    fun regions(country: String): List<String> = (REGIONS[country]?.let(::listOf) ?: if (country.isBlank()) REGIONS.values.toList() else emptyList()).flatMap { it.values }.distinct().sortedBy { code(it) }
    /** What's chosen from a list. Of the varieties, any number. A region may also be one that's missing on its list. */
    fun options(i: Info, country: String): List<String>? = when (i) { Info.Country -> countries; Info.Process -> processes; Info.Variety -> varieties; Info.RoastedFor -> roasts; Info.Region -> regions(country); Info.MainTaste -> TasteGroup.titles; else -> null }

    fun country(s: String): String? { val p = code(s); return COUNTRIES.filter { has(p, it.key) }.minByOrNull { p.indexOf(it.key) }?.value }
    fun process(s: String): String? { val p = code(s); return PROCESSES.entries.firstOrNull { has(p, it.key) }?.value }
    fun roast(s: String): String? = ROASTS[code(s).replace(Regex(" ?[,/+&] ?"), " and ")]
    /** [meant]: the text is about varieties, so names that are also places count. */
    fun varieties(s: String, meant: Boolean = true): List<String> { val p = code(s); val all = VARIETIES.filter { (meant || it.value !in UNSURE) && has(p, it.key) }
        val rest = all.filter { v -> var x = p; all.keys.filter { it != v.key && v.key in it }.forEach { x = x.replace(it, " | ") }; has(x, v.key) } // "Red Bourbon" isn't also a Bourbon
        return rest.entries.sortedBy { p.indexOf(it.key) }.map { it.value }.distinct() }
    fun region(s: String, country: String = ""): String? { val parts = s.split(',', '/', ';', '(', ')').map { it.trim() }.filter { it.isNotEmpty() && COUNTRIES[code(it)] == null }; val lists = REGIONS[country]?.let(::listOf) ?: REGIONS.values.toList()
        for (x in parts) for (l in lists) l[code(x)]?.let { return it }
        for (x in parts) for (l in lists) l.entries.firstOrNull { it.key.length > 3 && has(code(x), it.key) }?.let { return it.value }
        return parts.firstOrNull()?.replace(Regex("(?i)^(region|rejon|province of|departamento de|departament)\\s+|\\s+(region|county|department)$"), "")?.let(Label::tidy)?.split(' ')?.joinToString(" ") { if (it in setOf("de", "del", "la", "las", "los", "el", "do", "da", "dos", "of", "the", "y")) it else it.replaceFirstChar(Char::uppercase) }?.replaceFirstChar(Char::uppercase)?.ifBlank { null } }

    /** Metres, "1600" or "1750-1880". [bare]: also without a unit. */
    fun altitude(s: String, bare: Boolean = true): String? { val n = "(\\d[ .,'\u00a0]?\\d{3}|\\d{3})"; val m = Regex("(?<!\\d)$n(?: ?(?:m|masl|m n\\.?p\\.?m\\.?)? ?(?:-|–|—|to|do|bis|~) ?$n)?(?!\\d) ?(m\\b|masl|m\\.|meters|metres|mnpm|msnm|mamsl)?").findAll(plain(s)).firstOrNull { bare || it.groupValues[3].isNotEmpty() } ?: return null
        val all = m.groupValues.subList(1, 3).filter { it.isNotEmpty() }.map { it.filter(Char::isDigit).toInt() }.sorted().distinct(); return if (all.all { it in 300..3500 }) all.joinToString("-") else null }
    fun metres(s: String): List<Int> = altitude(s)?.split('-')?.map { it.toInt() }.orEmpty()
    /** The number in a score, if it can be one. */
    fun score(s: String): String? = Regex("(?<![\\d.,/-])(\\d\\d(?:[.,]\\d{1,2})?)(?![\\d%])").findAll(s).map { it.groupValues[1].replace(',', '.').toDouble() }.firstOrNull { it in 75.0..99.9 }?.let(::number)
    fun number(d: Double) = if (d % 1 == 0.0) "${d.roundToInt()}" else "$d"

    private val MONTHS = listOf("jan january januar sty styczen stycznia", "feb february februar lut luty lutego", "mar march marz marzec marca", "apr april kwi kwiecien kwietnia", "may mai maj maja", "jun june juni cze czerwiec czerwca", "jul july juli lip lipiec lipca", "aug august sie sierpien sierpnia", "sep sept september wrz wrzesien wrzesnia", "oct october okt oktober paz pazdziernik pazdziernika", "nov november lis listopad listopada", "dec december dez dezember gru grudzien grudnia",
        "spring fruhling fruhjahr wiosna wiosny", "summer sommer lato lata", "fall autumn herbst jesien jesieni", "winter zima zimy").map { it.split(' ') }
    private val SHORT = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec Spring Summer Fall Winter".split(' ')
    /** "Oct 2025", "Fall 2025", "Oct–Dec 2025", "Nov 2025 – Jan 2026" or "2025". */
    fun harvest(s: String): String? {
        val t = plain(s).replace(Regex("\\b(20\\d\\d)[-./](0[1-9]|1[0-2])\\b"), "$2 $1"); val when0 = mutableListOf<Pair<Int?, Int?>>()
        Regex("[a-z]+|(?<!\\d)20\\d\\d(?:/\\d\\d)?(?!\\d)|(?<!\\d)(?:0?[1-9]|1[0-2])(?=[ ./-]+20\\d\\d)").findAll(t).forEach { x -> val v = x.value
            val month = if (v[0].isLetter()) MONTHS.indexOfFirst { v in it }.takeIf { it >= 0 } else v.toInt0()?.takeIf { it in 1..12 }?.minus(1); val year = if (v.startsWith("20") && v.length >= 4) v.take(4).toInt() else null
            if (month != null) when0 += month to null else if (year != null) { if (when0.lastOrNull()?.let { it.first != null && it.second == null } == true) when0[when0.lastIndex] = when0.last().first to year else when0 += null to year; if ('/' in v) when0 += null to year / 100 * 100 + v.takeLast(2).toInt() } }
        if (when0.isEmpty()) return null; val a = when0.first(); val b = when0.last(); fun one(p: Pair<Int?, Int?>) = listOfNotNull(p.first?.let { SHORT[it] }, p.second).joinToString(" ")
        return if (a == b) one(a) else if (a.second == null && a.first != null) "${SHORT[a.first!!]}–${one(b)}" else if (a.second == b.second && b.first != null && a.first != null) "${SHORT[a.first!!]}–${one(b)}" else if (a.first == null && b.first == null) "${one(a)}–${one(b)}" else "${one(a)} – ${one(b)}"
    }
    private fun String.toInt0() = if ('/' in this) null else toIntOrNull()

    /** [s] the way it's kept, or null if it can't be that. Several varieties or tastes stand with commas between them. */
    fun fix(i: Info, s: String, country: String = ""): String? = when (i) {
        Info.Country -> country(s); Info.Process -> process(s); Info.RoastedFor -> roast(s); Info.Variety -> varieties(s).joinToString().ifEmpty { null }; Info.Region -> region(s, country)
        Info.Altitude -> altitude(s); Info.Score -> score(s); Info.Harvest -> harvest(s); Info.Taste -> Label.tidyList(s).ifBlank { null }; Info.MainTaste -> TasteGroup.placing(TasteGroup.placed(s)).ifEmpty { TasteGroup.of(s)?.title }; Info.Weight -> s.trim().toIntOrNull()?.takeIf { it in 50..3000 }?.toString()
        Info.Price -> Money.read(s); Info.Date -> runCatching { java.time.LocalDate.parse(s.trim()).toString() }.getOrNull(); Info.Decaf -> s.trim().ifEmpty { null }?.let { "Decaf" }; Info.Name, Info.Farm, Info.Roaster -> Label.tidy(s).ifBlank { null }
    }
    /** For people: metres and money with their unit. */
    fun shown(i: Info, v: String) = if (i == Info.MainTaste) (TasteGroup.of(v) ?: TasteGroup.most(TasteGroup.placed(v).values))?.title.orEmpty() else if (i == Info.Price) "${v.substringBefore(' ')} ${Money.sign(v.substringAfter(' ', ""))}" else if (i == Info.Altitude) metres(v).joinToString("–") { "%,d".format(java.util.Locale.US, it) }.let { if (it.isEmpty()) "" else "$it m" } else v
    internal fun near(metres: Int, feet: Int) = abs(feet * .3048 - metres) < 30
}
