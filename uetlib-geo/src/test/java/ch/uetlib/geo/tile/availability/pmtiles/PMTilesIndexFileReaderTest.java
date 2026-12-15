package ch.uetlib.geo.tile.availability.pmtiles;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

class PMTilesIndexFileReaderTest {
    @TempDir Path directory;

    @Test
    void readsRangesInAnyOrder() throws IOException {
        final var path = directory.resolve("data");
        Files.write(path, new byte[] {0, 1, 2, 3, 4});
        try (final var reader = new PMTilesIndexFileReader(path)) {
            assertArrayEquals(new byte[] {3, 4}, reader.read(3, 2));
            assertArrayEquals(new byte[] {0, 1}, reader.read(0, 2));
            assertArrayEquals(new byte[0], reader.read(5, 0));
            assertThrows(EOFException.class, () -> reader.read(4, 2));
            assertThrows(IllegalArgumentException.class, () -> reader.read(-1, 1));
        }
    }

    @Test
    void decompressesGzip() throws IOException {
        final var output = new ByteArrayOutputStream();
        try (final var gzip = new GZIPOutputStream(output)) {
            gzip.write(new byte[] {1, 2, 3});
        }
        final var path = directory.resolve("data");
        Files.write(path, new byte[0]);
        try (final var reader = new PMTilesIndexFileReader(path)) {
            assertArrayEquals(new byte[] {1, 2, 3}, reader.decompressGzip(output.toByteArray()));
        }
    }
}
