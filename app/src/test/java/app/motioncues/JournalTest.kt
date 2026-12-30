package app.motioncues

import android.app.Application
import android.content.Intent
import android.net.Uri
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JournalTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    @Before fun clean() { Journal.open(app); Journal.clear() }

    @Test fun `lines are one event each and easy to parse`() {
        Journal.add("ride", "what" to "enter", "secs" to 1.234f, "error" to IllegalStateException("two\nlines"))
        val line = Journal.read()
        assertTrue(line, Regex("""\S+ ride what=enter secs=1\.23 error="java.lang.IllegalStateException: two lines"\n""").matches(line))
    }

    @Test fun `size stays bounded and the newest lines survive`() {
        val filler = "x".repeat(10_000)
        repeat(350) { Journal.add("fill", "n" to it, "x" to filler) }
        assertTrue(Journal.read().length < 2_100_000)
        assertTrue(Journal.read().contains("n=349 "))
        assertEquals(2, File(app.getExternalFilesDir(null), "log").list()!!.size)
    }

    @Test fun `mode and look changes are recorded`() {
        Cues.update(app) { CuesState() }; Journal.clear()
        Cues.update(app) { it.copy(mode = Mode.AUTOMATIC, look = Look(tint = Tint.RED)) }
        assertTrue(Journal.read().contains(" mode to=AUTOMATIC")); assertTrue(Journal.read().contains("tint=RED"))
    }

    @Test fun `summary describes the ride`() {
        val s = MotionSummary()
        assertTrue(s.isEmpty)
        repeat(75) { s.sample(0.05f, 0f, 0.04f, false) }
        repeat(25) { s.sample(-2.5f, 0.5f, 0.04f, true) }
        s.frame(0.5f, 235f)
        s.frame(0.5f, 0f) // settling, not moving
        assertEquals(0.5f, s.details().toMap()["moving_secs"])
        val d = s.details().toMap()
        assertEquals(25f, d["hz"] as Float, 0.5f); assertEquals(2.5f, d["lat_max"])
        assertEquals("75/0/0/0/25/0", d["bands"]); assertEquals(25, d["handling_pct"]); assertEquals(0.5f, d["limit_secs"])
    }

    @Test fun `shared file holds the whole log`() {
        Journal.add("hello")
        @Suppress("DEPRECATION") val send = Journal.share(app).getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        @Suppress("DEPRECATION") val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals(Journal.read(), app.contentResolver.openInputStream(uri)!!.reader().readText())
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
