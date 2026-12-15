package ch.uetlib.geo.tile.availability.io

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode

/** Decodes TAV1 or TAV2 bytes into an availability tree. */
object TavDecoder {

    @JvmStatic
    fun decode(bytes: ByteArray): Tav {
        require(bytes.size >= 4) { "Truncated TAV header" }
        val version = when {
            bytes.copyOfRange(0, 4).contentEquals("TAV1".encodeToByteArray()) -> 1
            bytes.copyOfRange(0, 4).contentEquals("TAV2".encodeToByteArray()) -> 2
            else -> throw IllegalArgumentException("Invalid TAV magic")
        }
        val headerSize = if (version == 1) 12 else 8
        require(bytes.size >= headerSize) { "Truncated TAV header" }
        val minZoom = if (version == 1) bytes[4].toInt() and 0xff else 0
        val maxZoom = if (version == 1) bytes[5].toInt() and 0xff else 30
        require(maxZoom in minZoom..30) { "Invalid TAV1 zoom bounds" }
        require(version == 2 || bytes[6].toInt() == 0 && bytes[7].toInt() == 0) {
            "Unsupported TAV1 flags or reserved byte"
        }
        var crs = 0
        for (index in 0 until 4) {
            crs = crs or ((bytes[headerSize - 4 + index].toInt() and 0xff) shl (index * 8))
        }
        require(crs != 0) { "Invalid TAV1 CRS" }

        val root = readNode(BitReader(bytes, headerSize), 0, minZoom, version)
        return Tav(root = root, srid = crs)
    }

    private fun readNode(reader: BitReader, level: Int, minZoom: Int, version: Int): TavNode? =
        when (val code = reader.read(2)) {
            0 -> null
            1 -> {
                val depth = reader.read(5)
                uniformNode(level, minZoom, depth)
            }
            2, 3 -> {
                require(code != 3 || version == 2) { "Reserved TAV1 node code" }
                val topLeft = readNode(reader, level + 1, minZoom, version)
                val topRight = readNode(reader, level + 1, minZoom, version)
                val bottomLeft = readNode(reader, level + 1, minZoom, version)
                val bottomRight = readNode(reader, level + 1, minZoom, version)
                require(version == 1 || topLeft != null || topRight != null || bottomLeft != null || bottomRight != null) {
                    "TAV2 internal node must have at least one child"
                }
                InternalNode(
                    topLeft, topRight, bottomLeft, bottomRight,
                    present = if (version == 2) code == 2 else level >= minZoom,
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

    private class BitReader(private val bytes: ByteArray, start: Int) {
        private var byteIndex = start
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
