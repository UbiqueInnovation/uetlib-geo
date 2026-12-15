package ch.uetlib.geo.tile.availability.pmtiles;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.zip.GZIPInputStream;

/** Seekable, file-backed range reader. Close it after building the TAV. */
public final class PMTilesIndexFileReader implements PMTilesIndexReader, AutoCloseable {
    private final FileChannel channel;

    public PMTilesIndexFileReader(final Path path) throws IOException {
        channel = FileChannel.open(path, StandardOpenOption.READ);
    }

    @Override
    public byte[] read(final long offset, final int length) throws IOException {
        if (offset < 0 || length < 0) {
            throw new IllegalArgumentException("Invalid byte range");
        }
        if (length > 0 && offset > Long.MAX_VALUE - (length - 1L)) {
            throw new IllegalArgumentException("Byte range offset overflow");
        }
        final var bytes = new byte[length];
        final var buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, offset + buffer.position()) < 0) {
                throw new EOFException("Truncated PMTiles archive");
            }
        }
        return bytes;
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }

    @Override
    public byte[] decompressGzip(final byte[] bytes) throws IOException {
        try (final var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return gzip.readAllBytes();
        }
    }
}
