package industries.angelic.vintageresourcify.gui.pack

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.random.Random

class ResourcePackSelectionTest {
    private val a = File("root/a.zip")
    private val b = File("root/b.zip")
    private val c = File("root/c.zip")
    private val copy = File("other/a.zip")
    private val files = listOf(a, b, c, copy)

    @Test fun openingAChildOrResizingPreservesEveryUnsavedEdit() {
        val previous = listOf(a, b, c)
        val draft = listOf(c, copy, a)
        assertEquals(draft, ResourcePackSelection.reconcile(previous, draft, previous, files.toSet()).toList())
    }

    @Test fun enableAndDeleteMergeWithReorderingAndPendingChanges() {
        val previous = listOf(a, b)
        val draft = listOf(c, b, a)
        val applied = listOf(copy, b)
        assertEquals(listOf(copy, c, b), ResourcePackSelection.reconcile(previous, draft, applied, files.toSet()).toList())
    }

    @Test fun watcherAndReturnDoNotResurrectMissingPacksOrDuplicateAnEnable() {
        val random = Random(791)
        fun sample() = files.shuffled(random).take(random.nextInt(files.size + 1))
        repeat(5000) {
            val previous = sample()
            val draft = sample()
            val applied = sample()
            val present = sample().toSet()
            val merged = ResourcePackSelection.reconcile(previous, draft, applied, present).toList()
            val expected = (draft.toSet() - (previous - applied).toSet() + (applied - previous)).intersect(present)
            assertEquals(expected, merged.toSet())
            assertEquals(merged, ResourcePackSelection.reconcile(applied, merged, applied, present).toList())
            assertEquals(draft.filter { it in present },
                ResourcePackSelection.reconcile(previous, draft, previous, present).toList())
        }
    }
}
