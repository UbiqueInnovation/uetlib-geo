package ch.uetlib.geo.tile.availability.utils

import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** An availability query for a tile coordinate. */
internal class TavQuery(private val x: Int, private val y: Int, private val z: Int) {
    /** Returns false for invalid coordinates. */
    fun evaluate(root: TavNode?): Boolean {
        if (isInvalid()) {
            return false
        }
        return evaluate(root, 0)
    }

    private fun isInvalid(): Boolean =
        z < 0 || x < 0 || y < 0 || (z < 31 && (x >= (1 shl z) || y >= (1 shl z)))

    private fun evaluate(node: TavNode?, level: Int) =
        when (node) {
            null -> false
            is LeafNode -> z <= node.maxZoom
            is InternalNode -> evaluateMixed(level, node)
        }

    private fun evaluateMixed(level: Int, node: InternalNode): Boolean {
        if (level == z) {
            return node.present
        }
        val shift = z - level - 1
        val child = (coordinateBit(y, shift) shl 1) or coordinateBit(x, shift)
        val next =
            when (child) {
                0 -> node.topLeft
                1 -> node.topRight
                2 -> node.bottomLeft
                else -> node.bottomRight
            }
        return evaluate(next, level + 1)
    }

    private fun coordinateBit(coordinate: Int, shift: Int): Int {
        if (shift >= 31) {
            return 0
        }
        return (coordinate shr shift) and 1
    }
}
