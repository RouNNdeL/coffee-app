package coffee.app

import android.content.Intent
import android.nfc.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import coffee.app.nfc.TagIo
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

/** The real app with its real start, as the phone does it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h850dp-xhdpi")
class StartTest {
    @get:Rule val c = createEmptyComposeRule()
    private fun see(t: String) = c.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun shadowOf(l: android.os.Looper) = Shadows.shadowOf(l)

    @Test fun `it starts, turns and comes back to the same page`() {
        ActivityScenario.launch(MainActivity::class.java).use { a -> see("No coffees"); c.onNodeWithContentDescription("New").performClick(); see("Roast date"); a.recreate(); see("Roast date") }
    }
    @Test fun `a tag opens it`() {
        val i = Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java).setAction(NfcAdapter.ACTION_NDEF_DISCOVERED).putExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, arrayOf(TagIo.message("ABCDEFGH")))
        ActivityScenario.launch<MainActivity>(i).use { see("This tag isn't on a bag yet") }
    }
}
