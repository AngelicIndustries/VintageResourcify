package industries.angelic.vintageresourcify.gui.pack

import industries.angelic.vintageresourcify.gui.ResourcifyStyle
import org.lwjgl.input.Keyboard
import kotlin.math.roundToInt

/** Row-based scrolling for the vanilla pack screens. Drawing and hit testing use the same rail. */
internal class PopupScroll(private val wheelRows: Int = 1) {
    var offset = 0
        private set
    private var limit = 0
    private var page = 1
    private var grab: Int? = null
    private var rail = 0
    var top = 0
        private set
    var right = 0
        private set
    var thumbHeight = 0
        private set
    val left get() = right - ResourcifyStyle.SODIUM_SCROLLBAR_WIDTH
    val bottom get() = top + rail
    val inset get() = if (limit > 0) right - left + 2 else 0
    val dragging get() = grab != null
    val thumbTop get() = top + ((rail - thumbHeight) * (offset.toDouble() / limit.coerceAtLeast(1))).roundToInt()

    fun reset(first: Int = 0) {
        offset = first.coerceAtLeast(0)
        limit = 0
        release()
    }

    fun layout(right: Int, top: Int, height: Int, total: Int, visible: Int) {
        this.right = right
        this.top = top
        rail = height.coerceAtLeast(1)
        page = visible.coerceAtLeast(1)
        limit = (total - page).coerceAtLeast(0)
        offset = offset.coerceIn(0, limit)
        thumbHeight = (rail * page / total.coerceAtLeast(1)).coerceAtLeast(10).coerceAtMost(rail)
        if (limit == 0) release()
    }

    fun wheel(delta: Int) = move(-delta.compareTo(0) * wheelRows)

    fun key(code: Int) {
        when (code) {
            Keyboard.KEY_UP -> move(-1)
            Keyboard.KEY_DOWN -> move(1)
            Keyboard.KEY_PRIOR -> move(-page)
            Keyboard.KEY_NEXT -> move(page)
            Keyboard.KEY_HOME -> offset = 0
            Keyboard.KEY_END -> offset = limit
        }
    }

    private fun move(rows: Int) {
        offset = (offset + rows).coerceIn(0, limit)
    }

    fun contains(x: Int, y: Int) = limit > 0 && x in left until right && y in top until bottom

    fun press(x: Int, y: Int): Boolean {
        release()
        if (!contains(x, y)) return false
        when {
            y < thumbTop -> move(-page)
            y >= thumbTop + thumbHeight -> move(page)
            else -> grab = y - thumbTop
        }
        return true
    }

    fun drag(y: Int) {
        val start = grab ?: return
        // Many rows can map to one pixel. A stationary grab must preserve the exact row.
        if (y == thumbTop + start) return
        val travel = rail - thumbHeight
        if (travel > 0) offset = ((y - top - start).coerceIn(0, travel).toDouble() / travel * limit).roundToInt()
    }

    fun release() {
        grab = null
    }
}
