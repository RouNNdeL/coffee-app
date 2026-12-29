package coffee.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.runtime.CompositionLocalProvider
import coffee.app.ui.*
import java.io.File

/** Every test can run in another look too: COFFEE_LOOK=Mug. Its pictures get a folder of their own. */
val testLook = Look.entries.find { it.name == System.getenv("COFFEE_LOOK") } ?: Look.Plain

/** Where the pictures go. */
val pictureFolder = "build/pictures" + if (testLook == Look.Plain) "" else "-" + testLook.name
/** For tests about rows that a look with pictures moves below the edge of the screen: there it gets a longer one. */
annotation class Longer
class LongerScreen : org.junit.rules.TestWatcher() {
    override fun starting(d: org.junit.runner.Description) { if (testLook != Look.Plain && d.getAnnotation(Longer::class.java) != null) org.robolectric.RuntimeEnvironment.setQualifiers("+h1250dp") }
}
/** Draws a screen into build/pictures, to look at. */
fun ComposeContentTestRule.picture(name: String, /** A window of its own, over the page. */ dialog: Boolean = false, /** In the middle of a movement. */ moving: Boolean = false) {
    if (!moving) { mainClock.advanceTimeBy(1500); waitForIdle() }
    val f = File("$pictureFolder/$name.png"); f.parentFile!!.mkdirs()
    f.outputStream().use { (if (dialog) onNode(isDialog()) else onRoot()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
}
fun ComposeContentTestRule.show(content: @Composable () -> Unit) = setContent { CompositionLocalProvider(LocalLook provides testLook) { Box(Modifier.fillMaxSize().background(testLook.colors.black)) { content() } } }
