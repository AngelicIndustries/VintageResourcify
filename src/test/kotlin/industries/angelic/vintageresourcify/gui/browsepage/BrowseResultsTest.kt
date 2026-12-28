package industries.angelic.vintageresourcify.gui.browsepage

import org.junit.Assert.*
import org.junit.Test

class BrowseResultsTest {
    @Test fun offsetsFollowRawHitsWhileCardsKeepFirstOccurrence() {
        val results = BrowseResults<String> { it.substringBefore(':') }
        assertEquals(listOf("a:1", "b"), results.append(listOf("a:1", "b", "a:2"), 7))
        assertEquals(listOf("c"), results.append(listOf("b", "c"), 7))
        assertEquals(5, results.offset)
        assertTrue(results.hasMore)
        results.retry = true
        assertEquals(listOf("d", "e"), results.append(listOf("d", "e"), 7))
        assertFalse(results.retry)
        assertFalse(results.hasMore)
        assertEquals(listOf("a:1", "b", "c", "d", "e"), results.projects)
    }

    @Test fun stalledOrEmptyPagesStopPaginationDespiteProviderTotal() {
        for (page in listOf(emptyList(), listOf(2, 1))) {
            val results = BrowseResults<Int> { it.toString() }
            results.append(listOf(1, 2), Int.MAX_VALUE)
            assertTrue(results.append(page, Int.MAX_VALUE).isEmpty())
            assertFalse(results.hasMore)
            assertEquals(listOf(1, 2), results.projects)
        }
    }
}
