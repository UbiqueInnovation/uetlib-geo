package ch.uetlib.geo.tile.availability.pmtiles;

import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.zip.GZIPInputStream;

/** Reads exact byte ranges from an HTTP(S) resource. */
public final class PMTilesIndexUrlReader implements PMTilesIndexReader {
    private static final Logger logger = LoggerFactory.getLogger(PMTilesIndexUrlReader.class);
    private final URI url;
    private final HttpClient client;

    public PMTilesIndexUrlReader(final URI url) {
        if (!"http".equalsIgnoreCase(url.getScheme())
                && !"https".equalsIgnoreCase(url.getScheme())) {
            throw new IllegalArgumentException("URL must use HTTP or HTTPS");
        }
        this.url = url;
        client =
                HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(Duration.ofSeconds(30))
                        .build();
    }

    @Override
    public byte[] decompressGzip(final byte[] bytes) throws IOException {
        try (final var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return gzip.readAllBytes();
        }
    }

    @Override
    public byte[] read(final long offset, final int length)
            throws IOException, InterruptedException {
        if (offset < 0 || length < 0 || (length > 0 && offset > Long.MAX_VALUE - (length - 1L))) {
            throw new IllegalArgumentException("Invalid byte range");
        }
        if (length == 0) {
            return new byte[0];
        }
        final var end = offset + length - 1L;
        if (logger.isDebugEnabled()) {
            logger.debug(
                    "Requesting byte range {}-{} ({}) from {}",
                    offset,
                    end,
                    FileUtils.byteCountToDisplaySize(length),
                    url);
        }
        final var request =
                HttpRequest.newBuilder(url)
                        .timeout(Duration.ofMinutes(2))
                        .header("Range", "bytes=" + offset + "-" + end)
                        .header("Accept-Encoding", "identity")
                        .GET()
                        .build();
        final var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (final var body = response.body()) {
            if (response.statusCode() != 206) {
                throw new IOException(
                        "Server did not honor byte range: HTTP " + response.statusCode());
            }
            final var expectedRange = "bytes " + offset + "-" + end + "/";
            if (!response.headers()
                    .firstValue("Content-Range")
                    .orElse("")
                    .startsWith(expectedRange)) {
                throw new IOException("Unexpected Content-Range");
            }
            final var bytes = body.readNBytes(length);
            if (bytes.length != length || body.read() != -1) {
                throw new IOException("Unexpected range response length");
            }
            return bytes;
        }
    }
}
