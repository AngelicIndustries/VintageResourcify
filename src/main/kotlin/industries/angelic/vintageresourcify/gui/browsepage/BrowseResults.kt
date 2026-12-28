package industries.angelic.vintageresourcify.gui.browsepage

/** A provider offset counts raw hits, even when adjacent pages overlap. */
internal class BrowseResults<T>(private val id: (T) -> String) {
    private val seen = hashSetOf<String>()
    private val items = mutableListOf<T>()
    val projects: List<T> get() = items
    var offset = 0
        private set
    var total = 0
        private set
    var hasMore = false
        private set
    var retry = false

    fun append(page: List<T>, reportedTotal: Int): List<T> {
        val added = page.filter { seen.add(id(it)) }
        items.addAll(added)
        offset += page.size
        total = reportedTotal
        // Some endpoints ignore offset or repeat the last page indefinitely.
        hasMore = added.isNotEmpty() && offset < total
        retry = false
        return added
    }
}
