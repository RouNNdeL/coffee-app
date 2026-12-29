package coffee.app

import android.content.Intent
import android.nfc.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import coffee.app.nfc.TagIo
import org.junit.*
import org.junit.Assert.*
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
    /** Android can drop the app's wish to read tags without saying so. Then a blank tag opens Android's own page instead. */
    @Test fun `it asks for tags again when one is needed`() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication().packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_NFC, true)
        val nfc = NfcAdapter.getDefaultAdapter(RuntimeEnvironment.getApplication()); val shadow = Shadows.shadowOf(nfc).apply { setEnabled(true) }
        ActivityScenario.launch(MainActivity::class.java).use { a -> see("No coffees"); fun drop() { a.onActivity { nfc.disableReaderMode(it) }; assertFalse(shadow.isInReaderMode) }
            assertTrue("while it's open", shadow.isInReaderMode)
            drop(); a.onActivity { it.onWindowFocusChanged(true) }; assertTrue("back in front", shadow.isInReaderMode)
            drop(); a.onActivity { it.tags.wanted = true }; c.waitUntil(5_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); shadow.isInReaderMode }
            drop(); RuntimeEnvironment.getApplication().sendBroadcast(Intent(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED).putExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_ON)); c.waitUntil(5_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); shadow.isInReaderMode }
            a.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); assertFalse("not behind something else", shadow.isInReaderMode); a.onActivity { it.onWindowFocusChanged(true); it.tags.wanted = true }; shadowOf(android.os.Looper.getMainLooper()).idle(); assertFalse(shadow.isInReaderMode)
        }
    }
}
