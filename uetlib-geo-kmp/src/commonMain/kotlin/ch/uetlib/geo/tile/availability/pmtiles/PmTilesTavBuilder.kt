package ch.uetlib.geo.tile.availability.pmtiles

import ch.uetlib.geo.tile.availability.Tav
import ch.uetlib.geo.tile.availability.builder.ExplicitAvailabilityTavBuilder

/** Builds exact availability from PMTiles v3 directory ranges. */
class PmTilesTavBuilder(
    private val reader: PMTilesIndexReader,
    private val crs: Int = 3857,
) {
    init {
        require(crs != 0) { "CRS must not be zero" }
    }

    /** Missing ancestors at or above the minimum zoom are claimed and logged as a warning. */
    @Throws(Exception::class)
    fun build(): Tav {
        val builder = ExplicitAvailabilityTavBuilder(crs)
        PmTilesParser(reader).parseAvailableTiles { tile -> builder.add(tile.z, tile.x, tile.y) }
        return builder.build()
    }
}
