package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.io.Tav1Decoder
import ch.uetlib.geo.tile.availability.io.Tav1Encoder
import ch.uetlib.geo.tile.availability.node.LeafNode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TavDecoderTest {
    private val vector = byteArrayOf(
        0x54, 0x41, 0x56, 0x31, 0, 5, 0, 0, 0x11, 0x0f, 0, 0,
        0x91.toByte(), 0x25, 0x11, 0,
    )

    @Test
    fun decodesConformanceVector() {
        val tav = Tav1Decoder.decode(vector)
        assertEquals(0, tav.minZoom)
        assertEquals(5, tav.maxZoom)
        assertEquals(3857, tav.srid)
        assertTrue(tav.query(0, 0, 0))
        assertTrue(tav.query(2, 3, 3))
        assertTrue(tav.query(5, 31, 7))
        assertFalse(tav.query(5, 0, 0))
        assertFalse(tav.query(1, 0, 1))
        assertFalse(tav.query(2, 0, 2))
        assertContentEquals(vector, Tav1Encoder.encode(tav))
    }

    @Test
    fun rejectsInvalidHeadersAndTruncation() {
        for (size in 0 until vector.size) {
            assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(vector.copyOf(size)) }
        }
        for ((index, value) in listOf(0 to 0, 4 to 6, 5 to 31, 6 to 1, 7 to 1)) {
            val invalid = vector.copyOf()
            invalid[index] = value.toByte()
            assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(invalid) }
        }
        val zeroCrs = vector.copyOf()
        zeroCrs.fill(0, 8, 12)
        assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(zeroCrs) }
    }

    @Test
    fun rejectsReservedCodesAndInvalidDepths() {
        val invalid = vector.copyOf()
        invalid[12] = 0xc0.toByte()
        assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(invalid) }
        invalid[12] = 0x5f.toByte() // Constant depth exceeds maxZoom 5.
        assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(invalid) }
        invalid[12] = 0x90.toByte() // Mixed root, then constant depth zero at level one.
        invalid[13] = 0
        assertFailsWith<IllegalArgumentException> { Tav1Decoder.decode(invalid) }
    }

    @Test
    fun preservesSignedCrsAndIgnoresPaddingBits() {
        val encoded = Tav1Encoder.encode(Tav(root = LeafNode(0), srid = -1))
        encoded[encoded.lastIndex] = (encoded.last().toInt() or 1).toByte()
        val decoded = Tav1Decoder.decode(encoded)
        assertEquals(-1, decoded.srid)
        assertTrue(decoded.query(0, 0, 0))
    }

    @Test
    fun acceptsAdvisoryHeaderMaximumAboveTreeDepth() {
        val encoded = Tav1Encoder.encode(Tav(root = LeafNode(2), srid = 3857))
        encoded[4] = 4
        encoded[5] = 5
        val decoded = Tav1Decoder.decode(encoded)
        assertFalse(decoded.query(4, 0, 0))
    }
}
