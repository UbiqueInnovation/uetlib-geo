package ch.uetlib.geo.tile.availability.utils

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** Validates a TAV availability tree and its metadata. */
internal object TavValidator {
    fun validate(tav: Tav) {
        val maxZoom = tav.maxZoom
        require(tav.minZoom >= 0 && maxZoom <= 30 && tav.minZoom <= maxZoom && tav.srid != 0) {
            "Invalid TAV zoom bounds or CRS"
        }
        validateNode(tav.root, 0, maxZoom)
    }

    private fun validateNode(node: TavNode?, level: Int, maxZoom: Int) {
        when (node) {
            null -> Unit
            is LeafNode ->
                require(node.maxZoom in level..maxZoom) {
                    "Invalid constant node depth"
                }
            is InternalNode -> {
                require(level <= maxZoom) { "Present node exceeds header maxZoom" }
                require(
                    node.topLeft != null || node.topRight != null ||
                        node.bottomLeft != null || node.bottomRight != null,
                ) { "Internal node must have at least one child" }
                validateNode(node.topLeft, level + 1, maxZoom)
                validateNode(node.topRight, level + 1, maxZoom)
                validateNode(node.bottomLeft, level + 1, maxZoom)
                validateNode(node.bottomRight, level + 1, maxZoom)
            }
        }
    }
}
