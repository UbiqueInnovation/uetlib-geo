package ch.uetlib.geo.tile.availability.builder

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** Builds a TAV from explicitly available tiles in a single-root tile pyramid. */
class ExplicitAvailabilityTavBuilder(private val crs: Int) {
    private val root = BuilderNode()
    private var minZoom = 31

    /** Adds exactly this tile. Adding the same tile more than once has no effect. */
    fun add(z: Int, x: Int, y: Int) {
        require(z in 0..30 && x >= 0 && y >= 0 && x < (1 shl z) && y < (1 shl z)) {
            "Invalid tile coordinates"
        }
        minZoom = minOf(minZoom, z)
        add(root, 0, z, x, y)
    }

    private fun add(node: BuilderNode, level: Int, z: Int, x: Int, y: Int) {
        if (node.uniformMaxZoom >= z && (level < z || node.present)) {
            return
        }
        if (level == z) {
            node.present = true
            compact(node, level)
            return
        }

        if (node.uniformMaxZoom >= level) {
            val previousMaxZoom = node.uniformMaxZoom
            node.uniformMaxZoom = -1
            if (previousMaxZoom > level) {
                node.children = Array(4) { BuilderNode(true, previousMaxZoom) }
            }
        }
        val children = node.children ?: arrayOfNulls<BuilderNode>(4).also { node.children = it }
        val shift = z - level - 1
        val index = (((y shr shift) and 1) shl 1) or ((x shr shift) and 1)
        val child = children[index] ?: BuilderNode().also { children[index] = it }
        add(child, level + 1, z, x, y)
        compact(node, level)
    }

    private fun compact(node: BuilderNode, level: Int) {
        val children = node.children
        if (children == null) {
            if (node.present && node.uniformMaxZoom < 0) {
                node.uniformMaxZoom = level
            }
            return
        }
        val depth = children[0]?.uniformMaxZoom ?: return
        if (depth >= 0 && children.all { it != null && it.present && it.uniformMaxZoom == depth }) {
            node.children = null
            node.uniformMaxZoom = depth
        }
    }

    /** Builds the tree, preserving absent ancestors. An empty builder produces an empty tree. */
    fun build(): Tav {
        require(crs != 0) { "CRS must not be zero" }
        if (minZoom == 31) {
            return Tav(root = null, srid = crs)
        }
        return Tav(root = buildNode(root), srid = crs)
    }

    private fun buildNode(node: BuilderNode): TavNode {
        if (node.uniformMaxZoom >= 0) {
            val leaf = LeafNode(node.uniformMaxZoom)
            if (node.present) {
                return leaf
            }
            return InternalNode(leaf, leaf, leaf, leaf, present = false)
        }

        val children =
            checkNotNull(node.children).map { child ->
                child?.let { buildNode(it) }
            }
        val first = children[0]
        if (
            node.present &&
                first is LeafNode &&
                children.all { it is LeafNode && it.maxZoom == first.maxZoom }
        ) {
            return LeafNode(first.maxZoom)
        }
        return InternalNode(children[0], children[1], children[2], children[3], node.present)
    }

    private class BuilderNode(
        var present: Boolean = false,
        var uniformMaxZoom: Int = -1,
        var children: Array<BuilderNode?>? = null,
    )
}
