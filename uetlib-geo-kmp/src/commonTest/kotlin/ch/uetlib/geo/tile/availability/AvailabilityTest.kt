package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.builder.ExplicitAvailabilityTavBuilder
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.utils.TavQuery
import ch.uetlib.geo.tile.availability.utils.TavUtils
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AvailabilityTest {
    @Test
    fun findsShallowestPresentLevelIteratively() {
        assertEquals(null, TavUtils.shallowestPresentLevel(null))
        assertEquals(null, TavUtils.shallowestPresentLevel(InternalNode(null, null, null, null, false)))
        assertEquals(7, TavUtils.shallowestPresentLevel(LeafNode(10), 7))
        val deep = InternalNode(LeafNode(3), null, null, null, false)
        val root = InternalNode(deep, LeafNode(1), null, null, false)
        assertEquals(1, TavUtils.shallowestPresentLevel(root))
        assertEquals(0, TavUtils.shallowestPresentLevel(root.copy(present = true)))

        var chain: ch.uetlib.geo.tile.availability.node.TavNode = LeafNode(10000)
        repeat(10000) {
            chain = InternalNode(chain, null, null, null, false)
        }
        assertEquals(10000, TavUtils.shallowestPresentLevel(chain))
    }

    @Test
    fun detectsAbsentInternalNodes() {
        assertFalse(Tav(null, srid = 3857).hasMissingInternal)
        assertFalse(Tav(LeafNode(3), srid = 3857).hasMissingInternal)
        assertFalse(Tav(InternalNode(LeafNode(1), null, null, null), srid = 3857).hasMissingInternal)

        val missing = InternalNode(LeafNode(2), null, null, null, present = false)
        assertTrue(Tav(missing, srid = 3857).hasMissingInternal)
        for (index in 0..3) {
            val children = arrayOfNulls<ch.uetlib.geo.tile.availability.node.TavNode>(4)
            children[index] = missing
            val root = InternalNode(children[0], children[1], children[2], children[3])
            assertTrue(Tav(root, srid = 3857).hasMissingInternal)
        }
    }

    @Test
    fun queryRespectsMinimumZoom() {
        val builder = ExplicitAvailabilityTavBuilder(3857)
        builder.add(3, 0, 0)
        val tav = builder.build()
        assertFalse(tav.query(2, 0, 0))
        assertTrue(tav.query(3, 0, 0))
        assertFalse(TavQuery(0, 0, 2).evaluate(tav.root))
    }

    @Test
    fun deepestLevelAcceptsRootNode() {
        assertEquals(0, TavUtils.deepestLevel(null))
        assertEquals(4, TavUtils.deepestLevel(LeafNode(4)))
        assertEquals(1, TavUtils.deepestLevel(InternalNode(null, null, null, null), 1))
    }

    @Test
    fun buildsAvailabilityTree() {
        val absent = null
        val constant = LeafNode(12)
        val root = InternalNode(absent, constant, constant, absent)

        Tav(root, srid = 3857)

        assertSame(absent, root.topLeft())
        assertSame(constant, root.topRight())
        assertSame(constant, root.bottomLeft())
        assertSame(absent, root.bottomRight())
        assertEquals(12, constant.maxZoom())
        assertEquals(LeafNode(12), constant)
        assertEquals(InternalNode(absent, constant, constant, absent), root)
    }

    @Test
    fun queriesConformanceTree() {
        val tav =
            Tav(InternalNode(LeafNode(2), LeafNode(5), null, LeafNode(2)), srid = 3857)
        assertEquals(5, tav.maxZoom)
        assertTrue(tav.query(0, 0, 0))
        assertTrue(tav.query(2, 3, 3))
        assertTrue(tav.query(5, 31, 7))
        assertTrue(TavQuery(31, 7, 5).evaluate(tav.root))
        assertFalse(tav.query(5, 0, 0))
        assertFalse(tav.query(1, 0, 1))
        assertFalse(TavQuery(0, 1, 1).evaluate(tav.root))
        assertFalse(tav.query(2, 0, 2))
    }

    @Test
    fun rejectsInvalidCoordinatesAndHandlesMaximumZoom() {
        val tav = Tav(LeafNode(30), srid = 3857)
        assertTrue(tav.query(30, (1 shl 30) - 1, (1 shl 30) - 1))
        assertFalse(tav.query(-1, 0, 0))
        assertFalse(tav.query(31, 0, 0)) // Beyond the constant node's depth.
        assertFalse(tav.query(0, 1, 0))
        assertFalse(tav.query(2, -1, 0))
        assertFalse(tav.query(2, 0, 4))
    }

    @Test
    fun supportsZoomsAboveThirty() {
        val tav = Tav(InternalNode(LeafNode(40), null, null, null), srid = 3857)
        assertTrue(tav.query(31, 0, 0))
        assertFalse(tav.query(31, Int.MAX_VALUE, Int.MAX_VALUE))
        assertTrue(tav.query(32, Int.MAX_VALUE, Int.MAX_VALUE))
        assertTrue(tav.query(40, Int.MAX_VALUE, Int.MAX_VALUE))
        assertFalse(tav.query(41, 0, 0))
        assertFalse(tav.query(1, 1, 0))
    }

    @Test
    fun descendsMultipleMixedLevels() {
        val tav =
            Tav(
                InternalNode(
                    InternalNode(null, LeafNode(3), null, null),
                    null,
                    null,
                    null,
                ),
                srid = 3857,
            )
        assertTrue(tav.query(1, 0, 0))
        assertTrue(tav.query(3, 2, 1))
        assertFalse(tav.query(3, 0, 0))
        assertFalse(tav.query(4, 4, 2))
    }
}
