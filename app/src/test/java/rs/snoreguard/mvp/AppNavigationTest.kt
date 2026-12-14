package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNavigationTest {
    @Test fun subpagesHighlightParentAndGoBackToIt() {
        assertEquals(AppNavigation.REPORTS, AppNavigation.highlightedTab(AppNavigation.CLIPS))
        assertEquals(AppNavigation.NIGHT, AppNavigation.highlightedTab(AppNavigation.SETUP))
        assertEquals(AppNavigation.SETTINGS, AppNavigation.highlightedTab(AppNavigation.SETTINGS))
        assertEquals(AppNavigation.REPORTS, AppNavigation.backTarget(AppNavigation.CLIPS))
        assertEquals(AppNavigation.NIGHT, AppNavigation.backTarget(AppNavigation.SETUP))
        assertNull(AppNavigation.backTarget(AppNavigation.NIGHT))
        assertNull(AppNavigation.backTarget(AppNavigation.REPORTS))
    }
}
