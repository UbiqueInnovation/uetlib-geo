package ch.uetlib.geo.tile.availability.pmtiles

/** Reads archive ranges and optionally decompresses gzip-compressed directories. */
fun interface PMTilesIndexReader {
    @Throws(Exception::class) fun read(offset: Long, length: Int): ByteArray

    @Throws(Exception::class)
    fun decompressGzip(bytes: ByteArray): ByteArray {
        throw UnsupportedOperationException("Gzip decompression is not supported by this reader")
    }
}
