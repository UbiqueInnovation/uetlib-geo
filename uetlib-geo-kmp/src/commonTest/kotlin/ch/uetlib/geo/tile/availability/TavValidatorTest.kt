package ch.uetlib.geo.tile.availability

import ch.uetlib.geo.tile.availability.node.LeafNode
import ch.uetlib.geo.tile.availability.node.InternalNode
import ch.uetlib.geo.tile.availability.utils.TavValidator
import kotlin.test.Test
import kotlin.test.assertFailsWith

class TavValidatorTest {
    @Test
    fun internalNodesMustHaveAtLeastOneNonNullChild() {
        assertFailsWith<IllegalArgumentException> {
            TavValidator.validate(Tav(InternalNode(null, null, null, null), srid = 3857))
        }
        val absentChild = InternalNode(LeafNode(2), null, null, null, present = false)
        TavValidator.validate(Tav(InternalNode(absentChild, null, null, null), srid = 3857))
        val emptyChild = InternalNode(null, null, null, null, present = false)
        assertFailsWith<IllegalArgumentException> {
            TavValidator.validate(Tav(InternalNode(emptyChild, null, null, null), srid = 3857))
        }
    }

    @Test
    fun validatesMaximumZoom() {
        TavValidator.validate(Tav(LeafNode(30), srid = 3857))
        assertFailsWith<IllegalArgumentException> {
            TavValidator.validate(Tav(LeafNode(31), srid = 3857))
        }
    }
}
