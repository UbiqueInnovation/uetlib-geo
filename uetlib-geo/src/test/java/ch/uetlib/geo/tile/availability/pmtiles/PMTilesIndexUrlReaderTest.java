package ch.uetlib.geo.tile.availability.pmtiles;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

class PMTilesIndexUrlReaderTest {
    @Test
    void readsExactRangeAndRejectsInvalidResponses() throws Exception {
        final var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/range",
                exchange -> {
                    assertEquals("bytes=1-2", exchange.getRequestHeaders().getFirst("Range"));
                    assertEquals(
                            "identity", exchange.getRequestHeaders().getFirst("Accept-Encoding"));
                    exchange.getResponseHeaders().set("Content-Range", "bytes 1-2/5");
                    exchange.sendResponseHeaders(206, 2);
                    try (final var output = exchange.getResponseBody()) {
                        output.write(new byte[] {1, 2});
                    }
                });
        server.createContext(
                "/ignored",
                exchange -> {
                    final var bytes = "whole file".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (final var output = exchange.getResponseBody()) {
                        output.write(bytes);
                    }
                });
        server.createContext(
                "/wrong-range",
                exchange -> {
                    exchange.getResponseHeaders().set("Content-Range", "bytes 0-1/5");
                    exchange.sendResponseHeaders(206, 2);
                    try (final var output = exchange.getResponseBody()) {
                        output.write(new byte[] {0, 1});
                    }
                });
        server.start();
        try {
            final var base = "http://127.0.0.1:" + server.getAddress().getPort();
            final var reader = new PMTilesIndexUrlReader(URI.create(base + "/range"));
            assertArrayEquals(new byte[] {1, 2}, reader.read(1, 2));
            assertArrayEquals(new byte[0], reader.read(0, 0));
            assertThrows(IllegalArgumentException.class, () -> reader.read(-1, 1));
            assertThrows(
                    IOException.class,
                    () -> new PMTilesIndexUrlReader(URI.create(base + "/ignored")).read(1, 2));
            assertThrows(
                    IOException.class,
                    () -> new PMTilesIndexUrlReader(URI.create(base + "/wrong-range")).read(1, 2));
        } finally {
            server.stop(0);
        }
    }
}
