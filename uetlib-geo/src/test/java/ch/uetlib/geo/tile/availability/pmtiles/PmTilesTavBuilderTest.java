package ch.uetlib.geo.tile.availability.pmtiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

class PmTilesTavBuilderTest {
    @TempDir Path directory;

    @Test
    void readsCompressedRootWithoutReadingTileData() throws Exception {
        // Tile IDs 0..4, each with run length one.
        final byte[] entries = {5, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0};
        final var output = new ByteArrayOutputStream();
        try (final var gzip = new GZIPOutputStream(output)) {
            gzip.write(entries);
        }
        final var compressed = output.toByteArray();
        final var header = header(compressed.length, 2);
        final PMTilesIndexReader reader =
                (offset, length) -> {
                    if (offset == 0 && length == 127) {
                        return header;
                    }
                    if (offset != 127 || length != compressed.length) {
                        throw new IOException("Unexpected range");
                    }
                    return compressed;
                };
        final var gzipReader =
                new PMTilesIndexReader() {
                    @Override
                    public byte[] read(final long offset, final int length) throws Exception {
                        return reader.read(offset, length);
                    }

                    @Override
                    public byte[] decompressGzip(final byte[] bytes) throws IOException {
                        try (final var input =
                                new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                            return input.readAllBytes();
                        }
                    }
                };
        final var tav = new PmTilesTavBuilder(gzipReader, 3857).build();
        assertTrue(tav.query(0, 0, 0));
        assertTrue(tav.query(1, 0, 0));
        assertTrue(tav.query(1, 1, 1));
        assertFalse(tav.query(2, 0, 0));
    }

    @Test
    void readsLeafDirectoryUsingSeekableFile() throws Exception {
        final byte[] root = {1, 0, 0, 5, 1};
        final byte[] leaf = {1, 0, 1, 1, 1};
        final var header = header(root.length, 1);
        final var fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        fields.putLong(40, 132);
        fields.putLong(48, leaf.length);
        final var archive = new ByteArrayOutputStream();
        archive.write(header);
        archive.write(root);
        archive.write(leaf);
        final var file = directory.resolve("archive.pmtiles");
        Files.write(file, archive.toByteArray());
        try (final var reader = new PMTilesIndexFileReader(file)) {
            final var tav = new PmTilesTavBuilder(reader, 3857).build();
            assertTrue(tav.query(0, 0, 0));
            assertFalse(tav.query(1, 0, 0));
            assertThrows(IOException.class, () -> reader.read(archive.size(), 1));
        }
    }

    @Test
    void acceptsMissingAncestorsAndRejectsMalformedHeaders() throws Exception {
        final byte[] root = {2, 0, 5, 1, 1, 1, 1, 1, 0};
        final var header = header(root.length, 1);
        header[101] = 2;
        final var tav =
                new PmTilesTavBuilder((offset, _) -> offset == 0 ? header : root, 3857).build();
        assertFalse(tav.query(1, 0, 0));
        final var bad = Arrays.copyOf(header, header.length);
        bad[7] = 2;
        final var badBuilder = new PmTilesTavBuilder((_, _) -> bad, 3857);
        assertThrows(IllegalArgumentException.class, badBuilder::build);
    }

    @Test
    void decodesHilbertRunsAcrossZoomLevels() throws Exception {
        // Tile IDs 0..6: world, all z1 tiles, and the first two z2 tiles.
        final byte[] root = {1, 0, 7, 1, 1};
        final var header = header(root.length, 1);
        header[101] = 2;
        final var tav =
                new PmTilesTavBuilder((offset, _) -> offset == 0 ? header : root, 3857).build();
        assertTrue(tav.query(2, 0, 0));
        assertTrue(tav.query(2, 1, 0));
        assertFalse(tav.query(2, 1, 1));
        assertFalse(tav.query(2, 0, 1));
    }

    private static byte[] header(final int rootLength, final int compression) {
        final var header = new byte[127];
        final byte[] magic = {'P', 'M', 'T', 'i', 'l', 'e', 's'};
        System.arraycopy(magic, 0, header, 0, magic.length);
        header[7] = 3;
        header[97] = (byte) compression;
        header[101] = 1;
        final var fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        fields.putLong(8, 127);
        fields.putLong(16, rootLength);
        return header;
    }
}
