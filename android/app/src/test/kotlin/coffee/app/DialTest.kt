package coffee.app

import android.graphics.*
import androidx.core.content.res.ResourcesCompat
import coffee.app.ui.*
import coffee.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialTest {
    /** Phones are up to 2.4 times as tall as wide. The numbers stand on one plain colour, whatever the shape. */
    @Test fun `the lower end of a ring never shows`() { val f = ResourcesCompat.getFont(RuntimeEnvironment.getApplication(), R.font.mono_medium)!!; val paint = DialPainter(f, f, coffee.app.ui.Look.Plain.colors.dial)
        for (w in listOf(320, 360, 384, 412, 430)) for (h in listOf(616, 740, 800, 860, 1030)) for (n in 1..2) { val top = if (h < 640) 72f else 88f
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val ring = Ring(100.0, .5, 10.0, 50.0)
            paint.draw(Canvas(b), w.toFloat(), top, dialScale(h.toFloat()), h.toFloat(), List(n) { ring }, 100.0)
            for (x in listOf(w / 2, w / 4, w - 4)) for (y in (top + w * RIM).toInt() until h) assertEquals("$w x $h, $n rings, at $x $y", 0xFF151516.toInt(), b.getPixel(x, y)) } }
}
