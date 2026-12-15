package ch.uetlib.geo.tile.availability.utils

import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

internal object TavUtils {
    fun shallowestPresentLevel(node: TavNode?, level: Int = 0): Int? {
        if (node == null) {
            return null
        }
        val stack = ArrayDeque<Pair<TavNode, Int>>()
        stack.addLast(node to level)
        var minimum: Int? = null
        while (stack.isNotEmpty()) {
            val (current, depth) = stack.removeLast()
            if (minimum != null && depth >= minimum) {
                continue
            }
            when (current) {
                is LeafNode -> minimum = depth
                is InternalNode -> {
                    if (current.present) {
                        minimum = depth
                        continue
                    }
                    val childDepth = depth + 1
                    if (minimum != null && childDepth >= minimum) {
                        continue
                    }
                    current.bottomRight?.let { stack.addLast(it to childDepth) }
                    current.bottomLeft?.let { stack.addLast(it to childDepth) }
                    current.topRight?.let { stack.addLast(it to childDepth) }
                    current.topLeft?.let { stack.addLast(it to childDepth) }
                }
            }
        }
        return minimum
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
