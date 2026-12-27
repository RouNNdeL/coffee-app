package coffee.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import java.io.File

/** Draws a screen into build/pictures, to look at. */
fun ComposeContentTestRule.picture(name: String, /** A window of its own, over the page. */ dialog: Boolean = false) {
    mainClock.advanceTimeBy(1500); waitForIdle()
    val f = File("build/pictures/$name.png"); f.parentFile!!.mkdirs()
    f.outputStream().use { (if (dialog) onNode(isDialog()) else onRoot()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
}
fun ComposeContentTestRule.show(content: @Composable () -> Unit) = setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { content() } }
