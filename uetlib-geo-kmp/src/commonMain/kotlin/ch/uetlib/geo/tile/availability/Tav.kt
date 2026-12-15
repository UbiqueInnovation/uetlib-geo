package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.node.TavNode
import ch.uetlib.geo.tile.availability.utils.TavQuery
import ch.uetlib.geo.tile.availability.utils.TavUtils

class Tav internal constructor(val root: TavNode?, val srid: Int) {

    val minZoom: Int
        get() = TavUtils.shallowestPresentLevel(root) ?: 0

    val maxZoom: Int
        get() = TavUtils.deepestLevel(root)

    /** Whether any internal node is marked absent, including nodes below the minimum zoom. */
    val hasMissingInternal: Boolean
        get() = TavUtils.hasMissingInternal(root)

    /** Returns whether the tile exists, respecting the source's minimum zoom. */
    fun query(z: Int, x: Int, y: Int): Boolean {
        return TavQuery(x, y, z).evaluate(root)
    }
}
