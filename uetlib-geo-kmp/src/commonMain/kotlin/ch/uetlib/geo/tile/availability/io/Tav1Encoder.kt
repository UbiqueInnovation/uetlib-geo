package ch.uetlib.geo.tile.availability.io

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.TavNode
import ch.uetlib.geo.tile.availability.utils.TavValidator

/** Encodes an availability tree as TAV1 bytes. */
object Tav1Encoder {

    @JvmStatic
    fun encode(tav: Tav): ByteArray {
        TavValidator.validate(tav)
        val writer = BitWriter()
        writeHeader(writer, tav)
        writeNode(writer, tav.root, 0, tav.minZoom)
        return writer.finish()
    }

    private fun writeHeader(writer: BitWriter, tav: Tav) {
        writeMagic(writer)
        writeZoomBounds(writer, tav.minZoom, tav.maxZoom)
        writeFlagsAndReserved(writer)
        writeCrs(writer, tav.srid)
    }

    private fun writeMagic(writer: BitWriter) {
        for (byte in "TAV1".encodeToByteArray()) {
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
    ) {
        when (node) {
            null -> writer.write(0, 2)
            is LeafNode -> {
                writer.write(1, 2)
                writer.write(node.maxZoom, 5)
            }
            is InternalNode -> {
                val compactDepth = uniformDepthBelowMinimum(node, level, minZoom)
                if (compactDepth != null) {
                    writer.write(1, 2)
                    writer.write(compactDepth, 5)
                    return
                }
                require(node.present || level < minZoom) {
                    "TAV1 cannot encode non-present internal nodes at or above minimum zoom; use Tav1Compatibility.convert"
                }
                writer.write(2, 2)
                writeNode(writer, node.topLeft, level + 1, minZoom)
                writeNode(writer, node.topRight, level + 1, minZoom)
                writeNode(writer, node.bottomLeft, level + 1, minZoom)
                writeNode(writer, node.bottomRight, level + 1, minZoom)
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
        if (
            node.topLeft !== node.topRight ||
                node.topLeft !== node.bottomLeft ||
                node.topLeft !== node.bottomRight
        ) {
            return null
        }
        return uniformDepthBelowMinimum(node.topLeft, level + 1, minZoom)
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
