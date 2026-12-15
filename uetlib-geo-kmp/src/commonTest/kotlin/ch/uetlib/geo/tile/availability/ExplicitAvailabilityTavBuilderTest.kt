package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.builder.ExplicitAvailabilityTavBuilder
import ch.uetlib.geo.tile.availability.io.TavDecoder
import ch.uetlib.geo.tile.availability.io.TavEncoder
import ch.uetlib.geo.tile.availability.utils.Tav1Compatibility
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.random.Random

class ExplicitAvailabilityTavBuilderTest {
    @Test
    fun buildsRegionalCoverageWithImplicitAncestors() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(2, 1, 2)
        builder.add(3, 2, 4)
        builder.add(3, 2, 4)
        val tav = builder.build()
        assertEquals(2, tav.minZoom)
        assertEquals(3, tav.maxZoom)
        assertEquals(3857, tav.srid)
        assertFalse(tav.query(1, 0, 1))
        assertTrue(tav.query(2, 1, 2))
        assertTrue(tav.query(3, 2, 4))
        assertFalse(tav.query(3, 3, 4))
        val decoded = TavDecoder.decode(TavEncoder.encode(Tav1Compatibility.convert(tav)))
        assertTrue(decoded.query(3, 2, 4))
        assertFalse(decoded.query(3, 3, 4))
    }

    @Test
    fun warnsAboutGapsAtOrAboveMinimumZoom() {
        val warnings = mutableListOf<String>()
        val builder = ExplicitAvailabilityTavBuilder(3857, warnings::add)
        builder.add(0, 0, 0)
        builder.add(2, 0, 0)
        val tav = builder.build()
        assertFalse(tav.query(1, 0, 0))
        assertTrue(tav.query(2, 0, 0))
        assertTrue(warnings.isEmpty())
        builder.add(1, 0, 0)
        assertTrue(builder.build().query(2, 0, 0))
    }

    @Test
    fun warnsAboutMissingAncestorsInOtherBranches() {
        val warnings = mutableListOf<String>()
        val builder = ExplicitAvailabilityTavBuilder(3857, warnings::add)
        builder.add(1, 0, 0)
        builder.add(2, 2, 0)
        assertFalse(builder.build().query(1, 1, 0))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun deeperStartingZoomDoesNotWarnAboutShallowerAncestors() {
        val warnings = mutableListOf<String>()
        val builder = ExplicitAvailabilityTavBuilder(3857, warnings::add)
        builder.add(12, 0, 0)
        val tav = builder.build()
        assertEquals(12, tav.minZoom)
        assertFalse(tav.query(11, 0, 0))
        assertTrue(tav.query(12, 0, 0))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun supportsEmptyTreeAndValidatesInput() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        assertFalse(builder.build().query(0, 0, 0))
        assertFailsWith<IllegalArgumentException> { builder.add(-1, 0, 0) }
        assertFailsWith<IllegalArgumentException> { builder.add(31, 0, 0) }
        assertFailsWith<IllegalArgumentException> { builder.add(1, 2, 0) }
        assertFailsWith<IllegalArgumentException> { builder.add(1, 0, -1) }
        assertFailsWith<IllegalArgumentException> { ExplicitAvailabilityTavBuilder(0).build() }
    }

    @Test
    fun collapsesUniformChildrenWithoutAddingTiles() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(0, 0, 0)
        for (y in 0..1) {
            for (x in 0..1) {
                builder.add(1, x, y)
            }
        }
        val tav = builder.build()
        assertTrue(tav.query(1, 1, 1))
        assertFalse(tav.query(2, 0, 0))
        assertEquals(1, tav.maxZoom)
        assertEquals(13, TavEncoder.encode(tav).size)
    }

    @Test
    fun compactsIncrementallyAndExpandsForDeeperTiles() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        for (z in 0..3) {
            for (y in 0 until (1 shl z)) {
                for (x in 0 until (1 shl z)) {
                    builder.add(z, x, y)
                }
            }
            assertEquals(1, builder.retainedNodeCount())
        }
        builder.add(4, 0, 0)
        val tav = builder.build()
        assertTrue(tav.query(4, 0, 0))
        assertFalse(tav.query(4, 1, 0))
        assertTrue(tav.query(3, 7, 7))
        builder.add(4, 1, 0)
        builder.add(4, 0, 1)
        builder.add(4, 1, 1)
        assertTrue(builder.build().query(4, 1, 1))
        assertFalse(builder.build().query(4, 2, 0))
    }

    @Test
    fun preservesMissingAncestorWarningsAcrossCompaction() {
        val warnings = mutableListOf<String>()
        val builder = ExplicitAvailabilityTavBuilder(3857, warnings::add)
        for (y in 0..1) {
            for (x in 0..1) {
                builder.add(1, x, y)
            }
        }
        assertEquals(1, builder.retainedNodeCount())
        assertEquals(1, builder.build().minZoom)
        assertTrue(warnings.isEmpty())
        builder.add(2, 0, 0)
        builder.add(0, 0, 0)
        val tav = builder.build()
        assertTrue(tav.query(2, 0, 0))
        assertFalse(tav.query(2, 1, 0))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun reportsCompactedMissingAncestorWhenMinimumZoomMovesUp() {
        val warnings = mutableListOf<String>()
        val builder = ExplicitAvailabilityTavBuilder(3857, warnings::add)
        for (y in 0..1) {
            for (x in 0..1) {
                builder.add(2, x, y)
            }
        }
        builder.add(1, 1, 1)
        builder.build()
        assertFalse(builder.build().query(1, 0, 0))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun preservesCoverageForTilesAddedInMixedOrder() {
        val added = mutableSetOf<Triple<Int, Int, Int>>()
        for (z in 0..4) {
            for (y in 0 until (1 shl z)) {
                for (x in 0 until (1 shl z)) {
                    if ((x * 7 + y * 11 + z) % 3 != 0) {
                        added.add(Triple(z, x, y))
                    }
                }
            }
        }
        val builder = ExplicitAvailabilityTavBuilder(3857) {}
        for ((z, x, y) in added.shuffled(Random(1234))) {
            builder.add(z, x, y)
        }
        assertMixedOrderCoverage(builder.build(), added)
    }

    private fun assertMixedOrderCoverage(tav: Tav, added: Set<Triple<Int, Int, Int>>) {
        for (z in 0..4) {
            for (y in 0 until (1 shl z)) {
                for (x in 0 until (1 shl z)) {
                    val expected = Triple(z, x, y) in added
                    assertEquals(expected, tav.query(z, x, y), "tile $z/$x/$y")
                }
            }
        }
    }
}
