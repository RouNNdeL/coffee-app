package coffee.app.ui

import android.webkit.*
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.*
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.*
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.time.LocalDate

/** The camera's picture. Every frame is read on the phone; the lines come with their place on the screen. Nothing is stored or sent. */
@Composable fun Viewfinder(lines: (List<Seen>, String?) -> Unit) {
    val c = LocalContext.current; val owner = LocalLifecycleOwner.current; val see by rememberUpdatedState(lines)
    val reader = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val codes = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()) }
    val camera = remember { LifecycleCameraController(c).apply {
        setEnabledUseCases(CameraController.IMAGE_ANALYSIS); imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        // small print needs more than the usual 640 x 480
        imageAnalysisResolutionSelector = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(android.util.Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
        val main = ContextCompat.getMainExecutor(c)
        setImageAnalysisAnalyzer(main, MlKitAnalyzer(listOf(reader, codes), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main) { r ->
            r.getValue(reader)?.let { t -> see(t.textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { b -> Seen(l.text, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat()) } }, r.getValue(codes)?.firstNotNullOfOrNull { link(it.rawValue) }) }
        })
    } }
    DisposableEffect(owner) { camera.bindToLifecycle(owner); onDispose { camera.unbind(); reader.close(); codes.close() } }
    AndroidView({ PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER; controller = camera } }, Modifier.fillMaxSize())
}

val Info.title get() = when (this) { Info.Date -> "Roast date"; Info.Weight -> "Bag weight"; Info.Farm -> "Farm or station"; Info.RoastedFor -> "Roasted for"; Info.Score -> "Q score"; else -> name }
private fun shown(i: Info, v: String, today: LocalDate) = when (i) { Info.Altitude, Info.Price -> Facts.shown(i, v); Info.Date -> LocalDate.parse(v).short(today); Info.Weight -> "$v g"; else -> v }
/** What a tapped line can be; the rest is recognised by its form. */
private val CHOICES = listOf(Info.Name, Info.Taste) + (Info.FACTS - setOf(Info.Country, Info.Altitude, Info.RoastedFor))

/** The first web address in a text, always over https. */
fun link(s: String?): String? = Regex("(?i)\\b(?:https?://)?((?:[a-z0-9-]+\\.)+[a-z]{2,}(?::\\d+)?(?:[/?#][^\\s]*)?)").find(s.orEmpty())?.takeIf { it.value.startsWith("http", true) || '/' in it.value || it.value.startsWith("www.", true) || it.value.length == s!!.trim().length }?.let { "https://" + it.groupValues[1] }
fun host(link: String) = link.substringAfter("://").substringBefore('/').lowercase().removePrefix("www.")

/** The picture above, what's known below. The picture keeps its size when the list grows. */
@Composable private fun Looking(tall: Dp, picture: @Composable BoxScope.() -> Unit, panel: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().padding(bottom = tall).clipToBounds().background(Color(0xFF161617)), content = picture)
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = tall).background(C.black).padding(18.dp, 12.dp, 18.dp, 18.dp), Arrangement.spacedBy(12.dp), content = panel)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ColumnScope.Known(found: Map<Info, String>, today: LocalDate, next: String, reading: Reading = Reading(), again: (() -> Unit)? = null, on: () -> Unit) {
    Column(Modifier.height(210.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        ReadingLine(reading, again = again); val name = found[Info.Name]; T(name ?: "Name", 21, if (name == null) C.off else C.ink, W6, height = 1.18)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { listOf(Info.Date, Info.Weight).forEach { i -> val v = found[i]
            Column(Modifier.weight(1f).background(C.tile, RoundedCornerShape(14.dp)).padding(13.dp, 9.dp)) { T(i.title, 14, C.mut); T(v?.let { shown(i, it, today) } ?: "–", 21, if (v == null) C.off else C.ink, W5, lines = 1) } } }
        val rest = found.toSortedMap().filterKeys { it != Info.Name && it != Info.Date && it != Info.Weight }
        if (rest.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { rest.forEach { (i, v) -> Column { if (i != Info.Decaf) T(i.title, 14, C.mut); T(shown(i, v, today), 17) } } }
    }
    Big(next, Modifier.fillMaxWidth(), found.isNotEmpty(), onClick = on)
}
private val PANEL = 306.dp

/** Hold the camera at the bag and turn it: what's recognised lights up and fills the list below. [web]: already known from the shop's page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ScanPage(reader: LabelReader, web: Map<Info, String>, today: LocalDate, viewfinder: @Composable ((List<Seen>, String?) -> Unit) -> Unit, back: () -> Unit, open: (String?) -> Unit, /** What the button says as long as nothing is known. */ none: String = "Type it in", next: () -> Unit) {
    var lines by remember { mutableStateOf(emptyList<Seen>()) }; var found by remember { mutableStateOf(reader.found) }; var showing by remember { mutableStateOf(emptyList<Hit>()) }; var picked by remember { mutableStateOf<Seen?>(null) }; var code by remember { mutableStateOf<String?>(null) }
    val touch = LocalHapticFeedback.current; var had by remember { mutableIntStateOf(found.size) }
    LaunchedEffect(found.size) { if (found.size > had) touch.performHapticFeedback(HapticFeedbackType.SegmentTick); had = found.size }
    androidx.activity.compose.BackHandler(picked != null) { picked = null }
    Column(Modifier.fillMaxSize()) {
        BackBar(back, "Link") { open(null) }; val p = picked
        Looking(PANEL, {
            viewfinder { l, q -> if (picked == null) { lines = l; reader.frame(l); found = reader.found; showing = reader.showing }; if (q != null) code = q }
            Box(Modifier.fillMaxSize().semantics { contentDescription = "Camera" }.pointerInput(Unit) { detectTapGestures { o -> val m = 14.dp.toPx(); picked = lines.filter { o.x in it.left - m..it.right + m && o.y in it.top - m..it.bottom + m }.minByOrNull { kotlin.math.abs((it.top + it.bottom) / 2 - o.y) } } })
            Marks(if (p != null) listOf(Hit(Info.Name, "", p)) else showing) { p != null || it in found }
            code?.let { q -> Small("Open ${host(q)}", Modifier.align(Alignment.BottomCenter).padding(14.dp), chosen = true) { open(q) } }
        }) {
            if (p != null) {
                T(p.text, 19, weight = W6, lines = 2)
                FlowRow(Modifier.weight(1f, false), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { CHOICES.filter { Facts.fix(it, p.text) != null }.forEach { i -> Small(i.title, color = C.tile, size = 16) { reader.fix(i, p.text); found = reader.found; picked = null } } }
                Big("Cancel", Modifier.fillMaxWidth(), false) { picked = null }
            } else found.let { reader.over(web) }.let { Known(it, today, if (it.isEmpty()) none else "Next", on = next) }
        }
    }
}

/** A shop's page, opened like in a browser. Its text goes to [read] once per page, as soon as the page stops growing. */
@Composable fun ShopPage(url: String, known: Map<Info, String>, today: LocalDate, reading: Reading, page: @Composable (String, (Site) -> Unit) -> Unit, back: () -> Unit, read: (Site) -> Unit, none: String = "Type it in", next: () -> Unit) {
    var seen by remember { mutableStateOf<Site?>(null) }; val on by rememberUpdatedState(read)
    LaunchedEffect(seen?.url) { var last = -1; for (i in 0..7) { val n = seen?.lines?.size ?: return@LaunchedEffect; if (n > 3 && n == last) break; last = n; delay(1500) }; seen?.let(on) }
    Column(Modifier.fillMaxSize()) {
        BackBar(back)
        Looking(PANEL, { page(url) { seen = it } }) { Known(known, today, if (known.isEmpty()) none else "Next", reading, { seen?.let(on) }, next) }
    }
}
@Composable fun LinkPage(back: () -> Unit, open: (String) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    var t by remember { mutableStateOf("") }; val clip = LocalClipboard.current; val scope = rememberCoroutineScope(); val focus = remember { androidx.compose.ui.focus.FocusRequester() }; LaunchedEffect(Unit) { focus.requestFocus() }
    BackBar(back)
    Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
        Title("Link")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Entry(t, "roaster.com/coffee", Modifier.weight(1f).focusRequester(focus), androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Go), "Web address", { link(t)?.let(open) }) { t = it }
            Small("Paste", color = C.strip, height = 52.dp) { scope.launch { clip.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.let { x -> t = x; link(x)?.let(open) } } }
        }
    }
    Big("Open", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), enabled = link(t) != null) { link(t)?.let(open) }
}

/** The page itself. It's read from what the browser shows, a few times, because shops fill their pages bit by bit. */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable fun Browser(url: String, see: (Site) -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }; val on by rememberUpdatedState(see); var pages by remember { mutableIntStateOf(0) }; var crashes by remember { mutableIntStateOf(0) }
    // often while a page is new, then only now and then
    LaunchedEffect(web, pages) { val w = web ?: return@LaunchedEffect; var n = 0; while (true) { delay(if (n++ < 15) 1000 else 5000); w.evaluateJavascript(READ) { r -> site(r)?.let(on) } } }
    if (crashes < 3) key(crashes) { AndroidView({ c -> WebView(c).apply {
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false; settings.setSupportZoom(true); settings.builtInZoomControls = true; settings.displayZoomControls = false
        // stays in web pages, never opens other apps
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.scheme != "https" && r.url.scheme != "http"
            override fun onPageStarted(v: WebView, u: String?, icon: android.graphics.Bitmap?) { pages++ }
            // a page that's too much for the browser must not take the app with it
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { web = null; crashes++; return true }
        }
        loadUrl(url); web = this
    } }, Modifier.fillMaxSize(), onRelease = { if (web === it) web = null; it.destroy() }) }
}
private val READ by lazy { Label::class.java.getResource("/read-page.js")!!.readText() }
fun site(answer: String?): Site? = runCatching {
    val o = Json.parseToJsonElement(Json.parseToJsonElement(answer!!).jsonPrimitive.content).jsonObject; fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
    Site(s("url"), s("host"), s("title"), s("about"), o["lines"]!!.jsonArray.map { it.jsonPrimitive.content })
}.getOrNull()

/** Everything but the recognised text goes darker, which shows on a light bag as well as on a dark one. */
@Composable private fun Marks(hits: List<Hit>, sure: (Info) -> Boolean) {
    val dark by animateFloatAsState(if (hits.any { sure(it.info) }) .5f else 0f, tween(250))
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black.copy(alpha = dark)) }; hits.distinctBy { it.at }.forEach { h -> key(h.info) { Mark(h.at, sure(h.info)) } } }
}
/** Around a recognised text: thin while it's being read, bright once it counts. It glides along instead of jumping from frame to frame. */
@Composable private fun Mark(at: Seen, sure: Boolean) {
    val r by animateRectAsState(Rect(at.left, at.top, at.right, at.bottom), tween(120, easing = LinearEasing)); val a by animateFloatAsState(if (sure) 1f else 0f, tween(200))
    Canvas(Modifier.fillMaxSize()) { val m = 5.dp.toPx(); val o = Offset(r.left - m, r.top - m); val s = Size(r.width + 2 * m, r.height + 2 * m); val c = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
        drawRoundRect(Color.Black, o, s, c, blendMode = BlendMode.Clear); drawRoundRect(C.ink.copy(alpha = .55f + .45f * a), o, s, c, style = Stroke((1.5f + 1.5f * a).dp.toPx())) }
}
