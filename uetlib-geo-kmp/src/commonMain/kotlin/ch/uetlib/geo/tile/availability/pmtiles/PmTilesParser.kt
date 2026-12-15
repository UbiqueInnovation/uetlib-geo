package ch.uetlib.geo.tile.availability.pmtiles

/** Parses tiles declared by PMTiles v3 directory ranges. */
class PmTilesParser(
    private val reader: PMTilesIndexReader,
) {
    @Throws(Exception::class)
    fun parseAvailableTiles(consume: (Tile) -> Unit) {
        val header = readHeader()
        val root = readRange(header.rootOffset, header.rootLength)
        readDirectory(consume, header, root, 0)
    }

    private fun readHeader(): Header {
        val header = reader.read(0, 127)
        require(
            header.size == 127 &&
                header.copyOfRange(0, 7).contentEquals("PMTiles".encodeToByteArray()) &&
                header[7].toInt() == 3,
        ) {
            "Invalid PMTiles v3 header"
        }
        val parsed =
            Header(
                rootOffset = readLong(header, 8),
                rootLength = checkedLength(readLong(header, 16)),
                leafOffset = readLong(header, 40),
                leafLength = readLong(header, 48),
                compression = header[97].toInt() and 0xff,
                minZoom = header[100].toInt() and 0xff,
                maxZoom = header[101].toInt() and 0xff,
            )
        require(
            parsed.rootLength > 0 &&
                parsed.minZoom <= parsed.maxZoom &&
                parsed.maxZoom <= 30 &&
                parsed.compression in 1..2,
        ) {
            "Unsupported PMTiles directory compression or zoom bounds"
        }
        return parsed
    }

    private fun readRange(offset: Long, length: Int): ByteArray {
        val bytes = reader.read(offset, length)
        require(bytes.size == length) { "Incomplete PMTiles byte range" }
        return bytes
    }

    private fun readDirectory(
        consume: (Tile) -> Unit,
        header: Header,
        bytes: ByteArray,
        depth: Int,
    ) {
        require(depth <= 3) { "Maximum PMTiles directory depth exceeded" }
        val data = if (header.compression == 1) bytes else reader.decompressGzip(bytes)
        val directory = parseDirectory(data)
        var index = 0
        while (index < directory.ids.size) {
            if (directory.runs[index] != 0L) {
                val end = directory.ids[index] + directory.runs[index]
                for (tileId in directory.ids[index] until end) {
                    consume(decodeTileId(tileId, header))
                }
                index++
                continue
            }
            index = readLeaves(consume, header, directory, index, depth)
        }
    }

    private fun parseDirectory(data: ByteArray): Directory {
        val input = Varints(data)
        val entryCount = input.read()
        require(entryCount != 0L && entryCount <= data.size / 4) { "Invalid PMTiles directory entry count" }
        val count = entryCount.toInt()
        val ids = LongArray(count)
        val runs = LongArray(count)
        val lengths = LongArray(count)
        var id = 0L
        for (i in 0 until count) {
            id += input.read()
            require(i == 0 || id > ids[i - 1]) { "Unsorted PMTiles tile IDs" }
            ids[i] = id
        }
        for (i in 0 until count) {
            runs[i] = input.read()
        }
        for (i in 0 until count) {
            lengths[i] = input.read()
            require(lengths[i] != 0L) { "Invalid PMTiles entry length" }
        }
        val offsets = readOffsets(input, lengths)
        return Directory(ids, runs, lengths, offsets)
    }

    private fun readOffsets(input: Varints, lengths: LongArray): LongArray {
        val offsets = LongArray(lengths.size)
        for (i in lengths.indices) {
            val encoded = input.read()
            if (encoded == 0L) {
                require(i != 0) { "Invalid first PMTiles offset" }
                offsets[i] = offsets[i - 1] + lengths[i - 1]
                continue
            }
            offsets[i] = encoded - 1
        }
        return offsets
    }

    private fun readLeaves(
        consume: (Tile) -> Unit,
        header: Header,
        directory: Directory,
        first: Int,
        depth: Int,
    ): Int {
        require(depth < 3) { "Maximum PMTiles directory depth exceeded" }
        var index = first
        var total = 0L
        while (index < directory.ids.size && directory.runs[index] == 0L) {
            val offset = directory.offsets[index]
            val length = directory.lengths[index]
            require(offset <= header.leafLength && length <= header.leafLength - offset) {
                "PMTiles leaf outside leaf directory section"
            }
            if (index > first && offset != (directory.offsets[first] + total)) {
                break
            }
            total += length
            index++
        }
        val combined = readRange(header.leafOffset + directory.offsets[first], checkedLength(total))
        var position = 0
        for (entry in first until index) {
            val end = position + checkedLength(directory.lengths[entry])
            readDirectory(consume, header, combined.copyOfRange(position, end), depth + 1)
            position = end
        }
        return index
    }

    private fun decodeTileId(tileId: Long, header: Header): Tile {
        // PMTiles assigns consecutive ID ranges to zoom levels, starting with 0/0/0.
        var zoomStartId = 0L
        var tilesAtZoom = 1L
        var zoom = 0
        while (tileId - zoomStartId >= tilesAtZoom && zoom < 30) {
            zoomStartId += tilesAtZoom
            tilesAtZoom *= 4
            zoom++
        }
        require(
            tileId >= zoomStartId &&
                tileId - zoomStartId < tilesAtZoom &&
                zoom in header.minZoom..header.maxZoom
        ) {
            "PMTiles tile ID outside header zoom bounds"
        }
        return decodeHilbertPosition(zoom, tileId - zoomStartId)
    }

    private fun decodeHilbertPosition(zoom: Int, position: Long): Tile {
        // Each pair of bits selects a quadrant of the Hilbert curve, from smallest to largest.
        var remaining = position
        var x = 0
        var y = 0
        var quadrantSize = 1
        while (quadrantSize < (1 shl zoom)) {
            val quadrantX = ((remaining ushr 1) and 1).toInt()
            val quadrantY = ((remaining xor quadrantX.toLong()) and 1).toInt()
            if (quadrantY == 0) {
                // The lower quadrants rotate the curve; the right one is also reflected.
                if (quadrantX == 1) {
                    x = quadrantSize - 1 - x
                    y = quadrantSize - 1 - y
                }
                val previousX = x
                x = y
                y = previousX
            }
            x += quadrantSize * quadrantX
            y += quadrantSize * quadrantY
            remaining = remaining ushr 2
            quadrantSize = quadrantSize shl 1
        }
        return Tile(zoom, x, y)
    }

    data class Tile(val z: Int, val x: Int, val y: Int)

    private fun readLong(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) {
            value = value or ((bytes[offset + i].toLong() and 0xff) shl (i * 8))
        }
        require(value >= 0) { "PMTiles offset exceeds supported range" }
        return value
    }

    private fun checkedLength(value: Long): Int {
        require(value in 0..Int.MAX_VALUE.toLong()) { "PMTiles directory too large" }
        return value.toInt()
    }

    private data class Header(
        val rootOffset: Long,
        val rootLength: Int,
        val leafOffset: Long,
        val leafLength: Long,
        val compression: Int,
        val minZoom: Int,
        val maxZoom: Int,
    )

    @Suppress("ArrayInDataClass")
    private data class Directory(
        val ids: LongArray,
        val runs: LongArray,
        val lengths: LongArray,
        val offsets: LongArray,
    )

    private class Varints(private val bytes: ByteArray) {
        private var position = 0

        fun read(): Long {
            var value = 0L
            for (shift in 0 until 63 step 7) {
                require(position != bytes.size) { "Truncated PMTiles varint" }
                val current = bytes[position++].toInt() and 0xff
                value = value or ((current and 0x7f).toLong() shl shift)
                if (current and 0x80 == 0) {
                    return value
                }
            }
            throw IllegalArgumentException("PMTiles varint exceeds supported range")
        }
    }
}
