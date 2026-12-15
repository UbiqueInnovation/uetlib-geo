package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.io.TavDecoder
import ch.uetlib.geo.tile.availability.io.TavEncoder
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Tav2Test {
    private val vector = byteArrayOf(
        0x54, 0x41, 0x56, 0x32, 0x11, 0x0f, 0, 0, 0xd1.toByte(), 0,
    )

    @Test
    fun conformanceVector() {
        val tav = TavDecoder.decode(vector)
        assertEquals(3857, tav.srid)
        assertEquals(1, tav.minZoom)
        assertEquals(2, tav.maxZoom)
        assertTrue(TavEncoder.isV1Compatible(tav))
        assertFalse(tav.query(0, 0, 0))
        assertTrue(tav.query(1, 0, 0))
        assertTrue(tav.query(2, 1, 1))
        assertFalse(tav.query(1, 1, 0))
        assertFalse(tav.query(2, 0, 2))
        assertFalse(tav.query(3, 0, 0))
        assertContentEquals(vector, TavEncoder.encode(tav, 2))
    }

    @Test
    fun roundTripsAbsentInternalNodesAndEmptyTrees() {
        val tav = Tav(InternalNode(InternalNode(LeafNode(2), null, null, null, false), null, null, null), -1)
        val decoded = TavDecoder.decode(TavEncoder.encode(tav, 2))
        assertEquals(tav.root, decoded.root)
        assertEquals(-1, decoded.srid)
        assertFalse(TavEncoder.isV1Compatible(decoded))
        assertTrue(TavEncoder.isV1Compatible(Tav(null, 3857)))
        assertTrue(TavEncoder.isV1Compatible(Tav(LeafNode(0), 3857)))
        assertEquals(null, TavDecoder.decode(TavEncoder.encode(Tav(null, 3857), 2)).root)
        assertFailsWith<IllegalArgumentException> { TavEncoder.encode(tav, 1) }
        assertFailsWith<IllegalArgumentException> { TavEncoder.encode(tav, 3) }
    }

    @Test
    fun rejectsMalformedV2() {
        for (size in 0 until vector.size) {
            assertFailsWith<IllegalArgumentException> { TavDecoder.decode(vector.copyOf(size)) }
        }
        val zeroCrs = vector.copyOf().also { it.fill(0, 4, 8) }
        assertFailsWith<IllegalArgumentException> { TavDecoder.decode(zeroCrs) }
        val emptyInternal = vector.copyOf().also { it[8] = 0xc0.toByte(); it[9] = 0 }
        assertFailsWith<IllegalArgumentException> { TavDecoder.decode(emptyInternal) }
    }
}
