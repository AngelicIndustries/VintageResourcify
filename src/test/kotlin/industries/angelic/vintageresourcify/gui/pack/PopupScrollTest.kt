package industries.angelic.vintageresourcify.gui.pack

import org.junit.Assert.*
import org.junit.Test
import org.lwjgl.input.Keyboard
import java.util.Random

class PopupScrollTest {
    @Test fun wheelAndKeysClampToWholePages() {
        val scroll = PopupScroll(3)
        scroll.layout(100, 5, 80, 30, 8)
        scroll.wheel(-120)
        scroll.wheel(-1)
        scroll.wheel(0)
        assertEquals(6, scroll.offset)
        scroll.key(Keyboard.KEY_PRIOR)
        assertEquals(0, scroll.offset)
        scroll.key(Keyboard.KEY_NEXT)
        assertEquals(8, scroll.offset)
        scroll.key(Keyboard.KEY_END)
        scroll.wheel(-120)
        assertEquals(22, scroll.offset)
        scroll.key(Keyboard.KEY_HOME)
        assertEquals(0, scroll.offset)
    }

    @Test fun railIsSeparateFromActionsAndGrabbingDoesNotJump() {
        val scroll = PopupScroll()
        scroll.layout(100, 20, 100, 100, 10)
        assertFalse(scroll.press(scroll.left - 1, 25))
        assertFalse(scroll.press(100, 25))
        assertFalse(scroll.press(99, 120))
        assertTrue(scroll.press(99, 118))
        assertEquals(10, scroll.offset)
        assertFalse(scroll.dragging)
        assertTrue(scroll.press(scroll.left, scroll.thumbTop + 8))
        scroll.drag(38)
        assertEquals(10, scroll.offset)
        scroll.drag(250)
        assertEquals(90, scroll.offset)
        scroll.drag(-50)
        assertEquals(0, scroll.offset)
        scroll.release()
        scroll.drag(100)
        assertEquals(0, scroll.offset)
    }

    @Test fun shrinkingResultsAndReopeningReleaseTheThumb() {
        val scroll = PopupScroll()
        scroll.layout(100, 20, 200, 999, 10)
        scroll.wheel(-120)
        assertTrue(scroll.press(98, 24))
        scroll.drag(24)
        assertEquals(1, scroll.offset)
        scroll.release()
        scroll.key(Keyboard.KEY_END)
        assertTrue(scroll.press(98, 219))
        scroll.layout(100, 20, 200, 10, 10)
        assertFalse(scroll.dragging)
        assertEquals(0, scroll.inset)
        assertEquals(0, scroll.offset)
        assertFalse(scroll.press(98, 20))
        scroll.reset(100)
        scroll.layout(100, 20, 200, 21, 10)
        assertEquals(11, scroll.offset)
        assertTrue(scroll.press(98, 219))
        scroll.reset()
        assertFalse(scroll.dragging)
        assertEquals(0, scroll.offset)
    }

    @Test fun randomInputAndLayoutChangesKeepThumbAndContentInBounds() {
        val random = Random(1710)
        val scroll = PopupScroll(3)
        val keys = intArrayOf(Keyboard.KEY_HOME, Keyboard.KEY_END, Keyboard.KEY_NEXT, Keyboard.KEY_PRIOR,
            Keyboard.KEY_UP, Keyboard.KEY_DOWN)
        repeat(1000) {
            val total = random.nextInt(5000)
            val visible = 1 + random.nextInt(60)
            val height = 1 + random.nextInt(400)
            scroll.layout(180, 10, height, total, visible)
            repeat(100) {
                when (random.nextInt(7)) {
                    0 -> scroll.press(179, 10 + random.nextInt(height))
                    1 -> scroll.press(179, scroll.thumbTop)
                    2 -> scroll.drag(random.nextInt(800) - 200)
                    3 -> scroll.release()
                    4 -> scroll.key(keys[random.nextInt(keys.size)])
                    else -> scroll.wheel(random.nextInt())
                }
                assertTrue(scroll.offset in 0..(total - visible).coerceAtLeast(0))
                assertTrue(scroll.thumbTop >= scroll.top)
                assertTrue(scroll.thumbTop + scroll.thumbHeight <= scroll.bottom)
            }
        }
    }
}
