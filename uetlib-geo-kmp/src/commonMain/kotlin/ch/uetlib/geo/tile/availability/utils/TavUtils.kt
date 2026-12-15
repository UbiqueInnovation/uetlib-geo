package ch.uetlib.geo.tile.availability.utils

import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

internal object TavUtils {
    fun shallowestPresentLevel(node: TavNode?, level: Int = 0): Int? {
        return when (node) {
            null -> null
            is LeafNode -> level
            is InternalNode -> {
                if (node.present) {
                    return level
                }
                listOfNotNull(
                        shallowestPresentLevel(node.topLeft, level + 1),
                        shallowestPresentLevel(node.topRight, level + 1),
                        shallowestPresentLevel(node.bottomLeft, level + 1),
                        shallowestPresentLevel(node.bottomRight, level + 1),
                    )
                    .minOrNull()
            }
        }
    }

    /** Returns the deepest level claimed by the tree, or zero for an empty tree. */
    fun deepestLevel(node: TavNode?, currentLevel: Int = 0): Int =
        when (node) {
            null -> 0
            is LeafNode -> node.maxZoom
            is InternalNode ->
                maxOf(
                    currentLevel,
                    deepestLevel(node.topLeft, currentLevel + 1),
                    deepestLevel(node.topRight, currentLevel + 1),
                    deepestLevel(node.bottomLeft, currentLevel + 1),
                    deepestLevel(node.bottomRight, currentLevel + 1),
                )
        }

    fun hasMissingInternal(root: TavNode?): Boolean =
        when (root) {
            null,
            is LeafNode -> false
            is InternalNode ->
                !root.present ||
                    hasMissingInternal(root.topLeft) ||
                    hasMissingInternal(root.topRight) ||
                    hasMissingInternal(root.bottomLeft) ||
                    hasMissingInternal(root.bottomRight)
        }
}
