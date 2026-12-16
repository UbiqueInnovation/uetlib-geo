package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.builder.ExplicitAvailabilityTavBuilder
import ch.uetlib.geo.tile.availability.io.TavDecoder
import ch.uetlib.geo.tile.availability.io.TavEncoder
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.utils.Tav1Compatibility
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TavEncoderTest {
    @Test
    fun convertedTreeWithAbsentAncestorsCanBeEncodedAsV1() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(2, 0, 0)
        builder.add(4, 0, 0)
        val converted = Tav1Compatibility.convert(builder.build()) {}
        assertTrue(TavEncoder.isV1Compatible(converted))
        val decoded = TavDecoder.decode(TavEncoder.encode(converted, 1))
        assertFalse(decoded.query(0, 0, 0))
        assertFalse(decoded.query(1, 0, 0))
        assertTrue(decoded.query(2, 0, 0))
        assertTrue(decoded.query(3, 0, 0))
        assertTrue(decoded.query(4, 0, 0))
    }

    @Test
    fun conversionCompactsNewlyPresentUniformSubtrees() {
        val leaf = LeafNode(3)
        val missing = InternalNode(leaf, leaf, leaf, leaf, present = false)
        val original = Tav(InternalNode(missing, null, null, null), srid = 3857)
        val warnings = mutableListOf<String>()
        val converted = Tav1Compatibility.convert(original, warnings::add)
        val root = converted.root as InternalNode
        assertEquals(LeafNode(3), root.topLeft)
        assertFalse(original.query(1, 0, 0))
        assertTrue(converted.query(1, 0, 0))
        assertTrue(converted.query(3, 0, 0))
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("1/0/0"))
        assertTrue(TavDecoder.decode(TavEncoder.encode(converted, 1)).query(1, 0, 0))
    }

    @Test
    fun conversionDoesNotCompactAbsentNodesBelowMinimumZoom() {
        val leaf = LeafNode(1)
        val original = Tav(InternalNode(leaf, leaf, leaf, leaf, present = false), srid = 3857)
        val converted = Tav1Compatibility.convert(original) { error("Unexpected warning") }
        assertSame(original, converted)
        assertEquals(1, converted.minZoom)
        assertFalse(converted.query(0, 0, 0))
    }

    @Test
    fun conversionPreservesMinimumZoomAndCompatibleTrees() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(1, 0, 0)
        builder.add(3, 4, 0)
        val original = builder.build()
        val warnings = mutableListOf<String>()
        val compatible = Tav1Compatibility.convert(original, warnings::add)
        assertEquals(1, compatible.minZoom)
        assertFalse(compatible.query(0, 0, 0))
        assertFalse(original.query(2, 2, 0))
        assertTrue(compatible.query(2, 2, 0))
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("2 non-present tiles"))
        assertTrue(warnings.single().contains("1/1/0"))
        val decoded = TavDecoder.decode(TavEncoder.encode(compatible, 1))
        assertFalse(decoded.query(0, 0, 0))
        assertTrue(decoded.query(2, 2, 0))
        assertSame(
            compatible,
            Tav1Compatibility.convert(compatible) { error("Unexpected warning") },
        )
    }

    @Test
    fun warnsWhenEncodingMissingAncestorAsPresent() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(0, 0, 0)
        builder.add(2, 0, 0)
        val tav = builder.build()
        assertFalse(TavEncoder.isV1Compatible(tav))
        assertFalse(tav.query(1, 0, 0))
        val warnings = mutableListOf<String>()
        assertFailsWith<IllegalArgumentException> { TavEncoder.encode(tav, 1) }
        val compatible = Tav1Compatibility.convert(tav, warnings::add)
        assertFalse(tav.query(1, 0, 0))
        val decoded = TavDecoder.decode(TavEncoder.encode(compatible, 1))
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("1/0/0"))
        assertTrue(decoded.query(1, 0, 0))
    }

    @Test
    fun encodesConformanceVector() {
        val tav = Tav(InternalNode(LeafNode(2), LeafNode(5), null, LeafNode(2)), srid = 3857)
        assertContentEquals(
            byteArrayOf(
                0x54,
                0x41,
                0x56,
                0x31,
                0,
                5,
                0,
                0,
                0x11,
                0x0f,
                0,
                0,
                0x91.toByte(),
                0x25,
                0x11,
                0,
            ),
            TavEncoder.encode(tav, 1),
        )
    }

    @Test
    fun compactsUniformTilesAddedIndividually() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        for (x in 0..3) {
            for (y in 0..3) {
                builder.add(2, x, y)
            }
        }
        assertContentEquals(
            byteArrayOf(0x54, 0x41, 0x56, 0x31, 2, 2, 0, 0, 0x11, 0x0f, 0, 0, 0x44),
            TavEncoder.encode(builder.build(), 1),
        )
    }

    @Test
    fun rejectsInvalidHeadersAndTrees() {
        assertFailsWith<IllegalArgumentException> { TavEncoder.encode(Tav(null, srid = 0), 1) }
        assertFailsWith<IllegalArgumentException> {
            TavEncoder.encode(Tav(LeafNode(32), srid = 3857), 1)
        }
        assertFailsWith<IllegalArgumentException> {
            TavEncoder.encode(Tav(LeafNode(256), srid = 3857), 1)
        }
        val badChild = Tav(InternalNode(LeafNode(0), null, null, null), srid = 3857)
        assertFailsWith<IllegalArgumentException> { TavEncoder.encode(badChild, 1) }
    }

    @Test
    fun storesMinimumZoomInHeader() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(8, 0, 0)
        builder.add(10, 0, 0)
        val encoded = TavEncoder.encode(Tav1Compatibility.convert(builder.build()), 1)
        assertContentEquals(byteArrayOf(8, 10), encoded.copyOfRange(4, 6))
    }

    @Test
    fun emptyTreeHasZeroMaximumZoom() {
        val tav = Tav(null, srid = 3857)
        assertContentEquals(
            byteArrayOf(0x54, 0x41, 0x56, 0x31, 0, 0, 0, 0, 0x11, 0x0f, 0, 0, 0),
            TavEncoder.encode(tav, 1),
        )
        val decoded = TavDecoder.decode(TavEncoder.encode(tav, 1))
        assertNull(decoded.root)
        assertFalse(decoded.query(0, 0, 0))
    }
}
