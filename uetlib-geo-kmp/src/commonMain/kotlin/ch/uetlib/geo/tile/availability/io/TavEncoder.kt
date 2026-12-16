package ch.uetlib.geo.tile.availability.io

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode
import ch.uetlib.geo.tile.availability.utils.TavValidator

/** Encodes an availability tree as TAV1 or TAV2 bytes. */
object TavEncoder {

    @JvmStatic fun isV1Compatible(tav: Tav): Boolean = isV1Compatible(tav.root, 0, tav.minZoom)

    private fun isV1Compatible(node: TavNode?, level: Int, minZoom: Int): Boolean =
        when (node) {
            null,
            is LeafNode -> true
            is InternalNode ->
                (node.present || level < minZoom) &&
                    isV1Compatible(node.topLeft, level + 1, minZoom) &&
                    isV1Compatible(node.topRight, level + 1, minZoom) &&
                    isV1Compatible(node.bottomLeft, level + 1, minZoom) &&
                    isV1Compatible(node.bottomRight, level + 1, minZoom)
        }

    @JvmStatic
    fun encode(tav: Tav, version: Int): ByteArray {
        require(version in 1..2) { "Unsupported TAV version: $version" }
        TavValidator.validate(tav)
        require(version > 1 || isV1Compatible(tav)) { "The given TAV is not compatible with TAV1" }
        val writer = BitWriter()
        writeHeader(writer, tav, version)
        writeNode(writer, tav.root, 0, tav.minZoom, version)
        return writer.finish()
    }

    private fun writeHeader(writer: BitWriter, tav: Tav, version: Int) {
        writeMagic(writer, version)
        if (version == 1) {
            writeZoomBounds(writer, tav.minZoom, tav.maxZoom)
            writeFlagsAndReserved(writer)
        }
        writeCrs(writer, tav.srid)
    }

    private fun writeMagic(writer: BitWriter, version: Int) {
        for (byte in "TAV$version".encodeToByteArray()) {
            writer.write(byte.toInt(), 8)
        }
    }

    private fun writeZoomBounds(writer: BitWriter, minZoom: Int, maxZoom: Int) {
        writer.write(minZoom, 8)
        writer.write(maxZoom, 8)
    }

    private fun writeFlagsAndReserved(writer: BitWriter) {
        writer.write(0, 8)
        writer.write(0, 8)
    }

    private fun writeCrs(writer: BitWriter, crs: Int) {
        for (shift in 0 until 32 step 8) {
            writer.write(crs ushr shift and 0xff, 8)
        }
    }

    private fun writeNode(
        writer: BitWriter,
        node: TavNode?,
        level: Int,
        minZoom: Int,
        version: Int,
    ) {
        when (node) {
            null -> writer.write(0, 2)
            is LeafNode -> {
                writer.write(1, 2)
                writer.write(node.maxZoom, 5)
            }
            is InternalNode -> {
                val compactDepth =
                    if (version == 1) uniformDepthBelowMinimum(node, level, minZoom) else null
                if (compactDepth != null) {
                    writer.write(1, 2)
                    writer.write(compactDepth, 5)
                    return
                }
                require(version == 2 || node.present || level < minZoom) {
                    "TAV1 cannot encode non-present internal nodes at or above minimum zoom; use Tav1Compatibility.convert"
                }
                writer.write(if (version == 2 && !node.present) 3 else 2, 2)
                writeNode(writer, node.topLeft, level + 1, minZoom, version)
                writeNode(writer, node.topRight, level + 1, minZoom, version)
                writeNode(writer, node.bottomLeft, level + 1, minZoom, version)
                writeNode(writer, node.bottomRight, level + 1, minZoom, version)
            }
        }
    }

    private fun uniformDepthBelowMinimum(node: TavNode?, level: Int, minZoom: Int): Int? {
        if (node is LeafNode) {
            return node.maxZoom
        }
        if (node !is InternalNode || node.present || level >= minZoom) {
            return null
        }
        val first = node.topLeft
        val childLevel = level + 1
        val depth = uniformDepthBelowMinimum(first, childLevel, minZoom) ?: return null
        for (child in arrayOf(node.topRight, node.bottomLeft, node.bottomRight)) {
            if (child !== first && uniformDepthBelowMinimum(child, childLevel, minZoom) != depth) {
                return null
            }
        }
        return depth
    }

    private class BitWriter {
        private var bytes = ByteArray(64)
        private var size = 0
        private var current = 0
        private var count = 0

        fun write(value: Int, width: Int) {
            for (shift in width - 1 downTo 0) {
                current = (current shl 1) or (value ushr shift and 1)
                if (++count == 8) {
                    append(current)
                    current = 0
                    count = 0
                }
            }
        }

        fun finish(): ByteArray {
            if (count != 0) {
                append(current shl (8 - count))
            }
            return bytes.copyOf(size)
        }

        private fun append(value: Int) {
            if (size == bytes.size) {
                bytes = bytes.copyOf(bytes.size * 2)
            }
            bytes[size++] = value.toByte()
        }
    }
}
