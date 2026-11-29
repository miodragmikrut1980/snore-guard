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
                assertEquals(View.GONE,activity.findViewById<View>(R.id.testsPanel).visibility)
                activity.findViewById<Button>(R.id.testsToggle).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.testsPanel).visibility)
                activity.findViewById<Button>(R.id.tabStats).performClick()
                activity.findViewById<Button>(R.id.trendsToggle).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.trendsPanel).visibility)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.pageStats).visibility)
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.trendsPanel).visibility)
                activity.findViewById<Button>(R.id.tabClips).performClick()
                assertEquals(5,activity.findViewById<Spinner>(R.id.clipFilter).count)
                activity.findViewById<Button>(R.id.tabMonitor).performClick()
                assertEquals(View.VISIBLE,activity.findViewById<View>(R.id.testsPanel).visibility)
            }
        }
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
}
