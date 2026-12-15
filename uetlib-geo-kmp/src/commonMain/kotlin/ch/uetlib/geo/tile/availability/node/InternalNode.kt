package ch.uetlib.geo.tile.availability.node

data class InternalNode(
    val topLeft: TavNode?,
    val topRight: TavNode?,
    val bottomLeft: TavNode?,
    val bottomRight: TavNode?,
    val present: Boolean = true,
) : TavNode
