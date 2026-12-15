package ch.uetlib.geo.tile.availability.io

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** Decodes TAV1 bytes into an availability tree. */
object Tav1Decoder {

    @JvmStatic
    fun decode(bytes: ByteArray): Tav {
        require(bytes.size >= 12) { "Truncated TAV1 header" }
        require(bytes.copyOfRange(0, 4).contentEquals("TAV1".encodeToByteArray())) {
            "Invalid TAV1 magic"
        }
        val minZoom = bytes[4].toInt() and 0xff
        val maxZoom = bytes[5].toInt() and 0xff
        require(maxZoom in minZoom..30) { "Invalid TAV1 zoom bounds" }
        require(bytes[6].toInt() == 0 && bytes[7].toInt() == 0) {
            "Unsupported TAV1 flags or reserved byte"
        }
        var crs = 0
        for (index in 0 until 4) {
            crs = crs or ((bytes[8 + index].toInt() and 0xff) shl (index * 8))
        }
        require(crs != 0) { "Invalid TAV1 CRS" }

        val root = readNode(BitReader(bytes), 0, minZoom, maxZoom)
        return Tav(root = root, srid = crs)
    }

    private fun readNode(reader: BitReader, level: Int, minZoom: Int, maxZoom: Int): TavNode? =
        when (reader.read(2)) {
            0 -> null
            1 -> {
                val depth = reader.read(5)
                require(depth in level..maxZoom) { "Invalid TAV1 node depth" }
                uniformNode(level, minZoom, depth)
            }
            2 -> {
                require(level <= maxZoom) { "Present node exceeds header maxZoom" }
                InternalNode(
                    readNode(reader, level + 1, minZoom, maxZoom),
                    readNode(reader, level + 1, minZoom, maxZoom),
                    readNode(reader, level + 1, minZoom, maxZoom),
                    readNode(reader, level + 1, minZoom, maxZoom),
                    present = level >= minZoom,
                )
            }
            else -> throw IllegalArgumentException("Reserved TAV1 node code")
        }

    private fun uniformNode(level: Int, minZoom: Int, maxZoom: Int): TavNode? {
        if (maxZoom < minZoom) {
            return null
        }
        if (level >= minZoom) {
            return LeafNode(maxZoom)
        }
        val child = uniformNode(level + 1, minZoom, maxZoom)
        return InternalNode(child, child, child, child, present = false)
    }

    private class BitReader(private val bytes: ByteArray) {
        private var byteIndex = 12
        private var bitIndex = 0

        fun read(width: Int): Int {
            var value = 0
            repeat(width) {
                require(byteIndex < bytes.size) { "Truncated TAV1 body" }
                value = (value shl 1) or ((bytes[byteIndex].toInt() ushr (7 - bitIndex)) and 1)
                bitIndex++
                if (bitIndex == 8) {
                    bitIndex = 0
                    byteIndex++
                }
            }
            return value
        }
    }
}
