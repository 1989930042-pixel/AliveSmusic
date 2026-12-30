package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchResultsPhaseKeyTest {
    @Test fun loadingMoreKeepsResultsContentScope() {
        assertEquals("results", searchResultsPhaseKey("周杰伦", searching = true, hasResults = true))
        assertEquals("results", searchResultsPhaseKey("周杰伦", searching = false, hasResults = true))
    }

    @Test fun freshSearchShowsSearchingThenResultsOrEmpty() {
        assertEquals("searching", searchResultsPhaseKey("周杰伦", searching = true, hasResults = false))
        assertEquals("empty", searchResultsPhaseKey("周杰伦", searching = false, hasResults = false))
        assertEquals("idle", searchResultsPhaseKey("", searching = true, hasResults = false))
    }
}
