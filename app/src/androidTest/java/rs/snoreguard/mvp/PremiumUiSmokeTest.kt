package rs.snoreguard.mvp

import android.content.res.Configuration
import android.view.View
import android.widget.Button
import android.widget.Spinner
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PremiumUiSmokeTest {
    @Test fun tabsAndSectionsSurviveRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageMonitor).visibility)
                // Noć keeps only what is needed before sleep; details live in Reports.
                assertEquals(0, countViews(activity.findViewById(R.id.pageMonitor), NightFlowChartView::class.java))
                // Live numbers only while monitoring runs; nothing technical on the Noć screen otherwise.
                assertEquals(View.GONE,activity.findViewById<View>(R.id.liveCard).visibility)
                activity.findViewById<android.widget.Switch>(R.id.advancedModeSwitch).performClick()
                assertEquals(View.GONE,activity.findViewById<View>(R.id.liveCard).visibility)
                activity.findViewById<android.widget.Switch>(R.id.advancedModeSwitch).performClick()
                // The emulator has no nights, so the "Sinoć" card stays hidden.
                assertEquals(View.GONE,activity.findViewById<View>(R.id.lastNightCard).visibility)
                assertEquals(View.GONE,activity.findViewById<View>(R.id.pageSetup).visibility)
                activity.findViewById<View>(R.id.readyRow).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageSetup).visibility)
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.testsPanel).visibility)
                assertTrue(activity.findViewById<Button>(R.id.tabMonitor).isSelected)
                // Opening Priprema runs the readiness check without an extra tap.
                assertNotEquals("Proveri dozvole i režim štednje baterije pre spavanja.",
                    activity.findViewById<android.widget.TextView>(R.id.readinessStatus).text.toString())
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageSetup).visibility)
                activity.findViewById<Button>(R.id.setupBackButton).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageMonitor).visibility)
                activity.findViewById<Button>(R.id.tabStats).performClick()
                // Reports open on one night; details stay folded until asked for.
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.reportNightSection).visibility)
                assertEquals(View.GONE,activity.findViewById<View>(R.id.reportTrendsSection).visibility)
                assertEquals(View.GONE,activity.findViewById<View>(R.id.nightDetailsPanel).visibility)
                assertEquals("Nema završene noći",activity.findViewById<android.widget.TextView>(R.id.nightTitle).text.toString())
                // Without a night there is nothing to unfold or play.
                assertEquals(View.GONE,activity.findViewById<View>(R.id.nightDetailsToggle).visibility)
                assertEquals(View.GONE,activity.findViewById<View>(R.id.nightDetailsPanel).visibility)
                // Advanced mode on and off again must leave the extra trend charts hidden.
                activity.findViewById<android.widget.Switch>(R.id.advancedModeSwitch).performClick()
                activity.findViewById<android.widget.Switch>(R.id.advancedModeSwitch).performClick()
                activity.findViewById<Button>(R.id.reportTrendsTab).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.reportTrendsSection).visibility)
                assertEquals(View.GONE,activity.findViewById<View>(R.id.weekdayCard).visibility)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageStats).visibility)
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.reportTrendsSection).visibility)
                activity.findViewById<Button>(R.id.tabClips).performClick()
                assertEquals(5,activity.findViewById<Spinner>(R.id.clipFilter).count)
                activity.findViewById<Button>(R.id.tabMonitor).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageMonitor).visibility)
            }
        }
    }

    @Test fun settingsPutWatchBeforeSensitivityAndRecording() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.findViewById<Button>(R.id.tabSettings).performClick() }
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                fun y(id: Int): Int { val p = IntArray(2); activity.findViewById<View>(id).getLocationInWindow(p); return p[1] }
                assertTrue(y(R.id.watchChoiceButton) < y(R.id.sensitivitySegments))
                assertTrue(y(R.id.sensitivitySegments) < y(R.id.saveClipsSwitch))
            }
        }
    }

    @Test fun navigationAndScreenshotEvidence() {
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val settings=Settings(ApplicationProvider.getApplicationContext<android.content.Context>())
        val previous=settings.appearance
        val tabs=listOf(R.id.tabMonitor,R.id.tabStats,R.id.tabClips,R.id.tabSettings)
        val names=listOf("monitor","stats","clips","settings")
        try {
            for(mode in listOf("light","dark")) {
                settings.appearance=mode
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    for(i in tabs.indices) {
                        scenario.onActivity { activity ->
                            activity.findViewById<Button>(tabs[i]).performClick()
                            // The hidden Snimci button belongs to Izveštaji, which stays highlighted.
                            assertTrue(activity.findViewById<Button>(tabs[AppNavigation.highlightedTab(i)]).isSelected)
                            assertTrue(activity.findViewById<Button>(tabs[i]).compoundDrawables[1]!=null)
                            val scroll=activity.findViewById<android.widget.ScrollView>(R.id.pageScroll)
                            scroll.scrollTo(0,0)
                        }
                        instrumentation.waitForIdleSync()
                        // Idle on the main thread does not guarantee SurfaceFlinger has
                        // presented the new tab. Wait for a committed frame and focus.
                        val frame = java.util.concurrent.CountDownLatch(1)
                        scenario.onActivity { activity ->
                            val decor = activity.window.decorView
                            decor.viewTreeObserver.registerFrameCommitCallback { frame.countDown() }
                            decor.invalidate()
                        }
                        assertTrue("Frame not committed: ${mode}_${names[i]}",
                            frame.await(5, java.util.concurrent.TimeUnit.SECONDS))
                        instrumentation.waitForIdleSync()
                        android.os.SystemClock.sleep(350)
                        val bitmap=instrumentation.uiAutomation.takeScreenshot()
                        assertNotNull(bitmap)
                        val dir=java.io.File(instrumentation.targetContext.filesDir,"ui-evidence")
                        assertTrue(dir.isDirectory || dir.mkdirs())
                        java.io.File(dir,"${mode}_${names[i]}.png").outputStream().use {
                            assertTrue(bitmap!!.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
                        }
                        bitmap?.recycle()
                    }
                }
            }
        } finally { settings.appearance=previous }
    }

    @Test fun explicitThemesUseCorrectResources() {
        val settings = Settings(ApplicationProvider.getApplicationContext<android.content.Context>())
        val previous = settings.appearance
        try {
            for ((mode,expected) in listOf("light" to Configuration.UI_MODE_NIGHT_NO,
                "dark" to Configuration.UI_MODE_NIGHT_YES)) {
                settings.appearance=mode
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    scenario.onActivity { activity ->
                        assertEquals(expected,activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                        assertNotEquals(activity.getColor(R.color.text_primary),activity.getColor(R.color.background))
                        activity.findViewById<Button>(R.id.tabSettings).performClick()
                        assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.appearanceButton).visibility)
                    }
                }
            }
        } finally { settings.appearance=previous }
    }

    private fun countViews(root: View, type: Class<*>): Int =
        (if (type.isInstance(root)) 1 else 0) + if (root is android.view.ViewGroup)
            (0 until root.childCount).sumOf { countViews(root.getChildAt(it), type) } else 0
}
