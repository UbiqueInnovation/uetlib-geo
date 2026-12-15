package ch.uetlib.geo.tile.availability.pmtiles

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PmTilesTavBuilderTest {
    @Test
    fun parserCallsBackForEachTileOnEveryRead() {
        val directory = byteArrayOf(1, 0, 7, 1, 1)
        val header = header(directory.size, 1, 2)
        var reads = 0
        val parser = PmTilesParser(PMTilesIndexReader { offset, _ ->
            reads++
            if (offset == 0L) header else directory
        })
        assertEquals(0, reads)
        val tiles = mutableListOf<PmTilesParser.Tile>()
        parser.parseAvailableTiles { tiles.add(it) }
        assertEquals(7, tiles.size)
        assertEquals(PmTilesParser.Tile(0, 0, 0), tiles.first())
        assertEquals(listOf(0, 1, 1, 1, 1, 2, 2), tiles.map { it.z })
        assertEquals(2, reads)
        parser.parseAvailableTiles {}
        assertEquals(4, reads)
    }

    @Test
    fun combinesAdjacentLeafDirectoryRanges() {
        val root = byteArrayOf(2, 0, 1, 0, 0, 5, 5, 1, 0)
        val leaves = byteArrayOf(1, 0, 1, 1, 1, 1, 1, 1, 1, 1)
        val header = header(root.size, 1, 1)
        header[40] = (127 + root.size).toByte()
        header[48] = leaves.size.toByte()
        val ranges = mutableListOf<Pair<Long, Int>>()
        val reader = PMTilesIndexReader { offset, length ->
            ranges.add(offset to length)
            when (offset) {
                0L -> header
                127L -> root
                (127 + root.size).toLong() -> leaves
                else -> error("Unexpected range")
            }
        }
        val tav = PmTilesTavBuilder(reader).build()
        assertTrue(tav.query(0, 0, 0))
        assertTrue(tav.query(1, 0, 0))
        assertFalse(tav.query(1, 1, 1))
        assertEquals(listOf(0L to 127, 127L to root.size, (127 + root.size).toLong() to leaves.size), ranges)
    }

    @Test
    fun keepsNonAdjacentLeafDirectoryRangesSeparate() {
        val root = byteArrayOf(2, 0, 1, 0, 0, 5, 5, 1, 7)
        val first = byteArrayOf(1, 0, 1, 1, 1)
        val second = byteArrayOf(1, 1, 1, 1, 1)
        val header = header(root.size, 1, 1)
        header[40] = (127 + root.size).toByte()
        header[48] = 11
        val ranges = mutableListOf<Pair<Long, Int>>()
        val reader = PMTilesIndexReader { offset, length ->
            ranges.add(offset to length)
            when (offset) {
                0L -> header
                127L -> root
                (127 + root.size).toLong() -> first
                (127 + root.size + 6).toLong() -> second
                else -> error("Unexpected range")
            }
        }
        val tav = PmTilesTavBuilder(reader).build()
        assertTrue(tav.query(1, 0, 0))
        assertEquals(listOf(
            0L to 127, 127L to root.size, (127 + root.size).toLong() to 5,
            (127 + root.size + 6).toLong() to 5,
        ), ranges)
    }

    @Test
    fun readsGzipDirectoryAndHilbertRuns() {
        val directory = byteArrayOf(1, 0, 7, 1, 1)
        val compressed = byteArrayOf(31, 139.toByte(), 8, 0, 0, 0, 0, 0, 0, 255.toByte(), 99, 100, 96, 103, 100, 4, 0, 255.toByte(), 201.toByte(), 17, 144.toByte(), 5, 0, 0, 0)
        val header = header(compressed.size, 2, 2)
        val reader = PMTilesIndexReader { offset, length ->
            if (offset == 0L && length == 127) {
                return@PMTilesIndexReader header
            }
            assertTrue(offset == 127L && length == compressed.size)
            compressed
        }
        assertFailsWith<UnsupportedOperationException> { PmTilesTavBuilder(reader).build() }
        val gzipReader = object : PMTilesIndexReader {
            override fun read(offset: Long, length: Int): ByteArray = reader.read(offset, length)
            override fun decompressGzip(bytes: ByteArray): ByteArray {
                assertContentEquals(compressed, bytes)
                return directory
            }
        }
        val tav = PmTilesTavBuilder(gzipReader, 4326).build()
        assertEquals(4326, tav.srid)
        assertTrue(tav.query(0, 0, 0))
        assertTrue(tav.query(2, 0, 0))
        assertTrue(tav.query(2, 1, 0))
        assertFalse(tav.query(2, 1, 1))
    }

    @Test
    fun acceptsMissingAncestorsAndRejectsBadHeader() {
        val root = byteArrayOf(2, 0, 5, 1, 1, 1, 1, 1, 0)
        val bytes = header(root.size, 1, 2)
        val reader = PMTilesIndexReader { offset, _ -> if (offset == 0L) bytes else root }
        assertFalse(PmTilesTavBuilder(reader).build().query(1, 0, 0))
        bytes[7] = 2
        assertFailsWith<IllegalArgumentException> {
            PmTilesTavBuilder(reader).build()
        }
        assertFailsWith<IllegalArgumentException> {
            PmTilesTavBuilder(PMTilesIndexReader { _, _ -> ByteArray(12) }).build()
        }
        assertFailsWith<IllegalArgumentException> {
            PmTilesTavBuilder(reader, 0).build()
        }
    }

    @Test
    fun constructorValidatesCrsWithoutReading() {
        var reads = 0
        assertFailsWith<IllegalArgumentException> {
            PmTilesTavBuilder(PMTilesIndexReader { _, _ ->
                reads++
                ByteArray(0)
            }, 0)
        }
        assertEquals(0, reads)
    }

    private fun header(rootLength: Int, compression: Int, maxZoom: Int): ByteArray {
        val bytes = ByteArray(127)
        "PMTiles".encodeToByteArray().copyInto(bytes)
        bytes[7] = 3
        bytes[8] = 127
        for (i in 0..3) {
            bytes[16 + i] = (rootLength ushr (8 * i)).toByte()
        }
        bytes[97] = compression.toByte()
        bytes[101] = maxZoom.toByte()
        return bytes
    }
}
