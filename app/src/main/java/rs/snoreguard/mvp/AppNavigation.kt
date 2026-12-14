package rs.snoreguard.mvp

/** Page indexes and the parent of each subpage (bottom-bar highlight and back target). */
object AppNavigation {
    const val NIGHT = 0
    const val REPORTS = 1
    const val CLIPS = 2
    const val SETTINGS = 3
    const val SETUP = 4
    const val PAGE_COUNT = 5

    private val parents = mapOf(CLIPS to REPORTS, SETUP to NIGHT)

    fun highlightedTab(page: Int): Int = parents[page] ?: page

    /** Null means back leaves the app, as on the main tabs. */
    fun backTarget(page: Int): Int? = parents[page]
}
