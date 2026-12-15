package ch.uetlib.geo.tile.availability.node

data class LeafNode(val maxZoom: Int) : TavNode {
    fun maxZoom(): Int = maxZoom
}
