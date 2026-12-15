package ch.uetlib.geo.tile.availability.utils

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** Converts availability trees to the presence model supported by TAV1. */
object Tav1Compatibility {
    /**
     * Claims missing internal tiles at or above the minimum zoom as present. Nodes below the
     * minimum zoom remain absent. Uniform present subtrees are compacted. The original tree is not
     * modified.
     */
    @JvmStatic
    @JvmOverloads
    fun convert(tav: Tav, onWarning: (String) -> Unit = { println("WARNING: $it") }): Tav {
        val changes = Changes()
        val root = convertNode(tav.root, 0, 0, 0, tav.minZoom, changes)
        if (changes.count > 0) {
            onWarning(
                "TAV1 claims ${changes.count} non-present tiles as present; first: ${changes.first}",
            )
        }
        return if (root === tav.root) tav else Tav(root, tav.srid)
    }

    private fun convertNode(
        node: TavNode?,
        level: Int,
        x: Int,
        y: Int,
        minZoom: Int,
        changes: Changes,
    ): TavNode? {
        return when (node) {
            null,
            is LeafNode -> node
            is InternalNode -> convertInternalNode(node, level, minZoom, changes, x, y)
        }
    }

    private fun convertInternalNode(
        node: InternalNode,
        level: Int,
        minZoom: Int,
        changes: Changes,
        x: Int,
        y: Int,
    ): TavNode {
        val present = node.present || level >= minZoom
        if (!node.present && present) {
            if (changes.count == 0L) {
                changes.first = "$level/$x/$y"
            }
            changes.count++
        }
        val topLeft = convertNode(node.topLeft, level + 1, x * 2, y * 2, minZoom, changes)
        val topRight = convertNode(node.topRight, level + 1, x * 2 + 1, y * 2, minZoom, changes)
        val bottomLeft = convertNode(node.bottomLeft, level + 1, x * 2, y * 2 + 1, minZoom, changes)
        val bottomRight =
            convertNode(node.bottomRight, level + 1, x * 2 + 1, y * 2 + 1, minZoom, changes)
        if (
            present &&
                topLeft is LeafNode &&
                topRight is LeafNode &&
                bottomLeft is LeafNode &&
                bottomRight is LeafNode &&
                topLeft.maxZoom == topRight.maxZoom &&
                topLeft.maxZoom == bottomLeft.maxZoom &&
                topLeft.maxZoom == bottomRight.maxZoom
        ) {
            return topLeft
        }
        if (
            present == node.present &&
                topLeft === node.topLeft &&
                topRight === node.topRight &&
                bottomLeft === node.bottomLeft &&
                bottomRight === node.bottomRight
        ) {
            return node
        }
        return InternalNode(topLeft, topRight, bottomLeft, bottomRight, present)
    }

    private class Changes {
        var count = 0L
        var first = ""
    }
}
