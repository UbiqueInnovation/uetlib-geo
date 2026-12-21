package ch.uetlib.geo.kml.parser;

import static org.junit.jupiter.api.Assertions.*;

import static java.util.Objects.requireNonNull;

import ch.uetlib.geo.kml.models.KmlDocument;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

class KmlParserTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/kml/sample.kml.gz",
                "/kml/sample2.kml.gz",
                "/kml/lt.kml.gz",
                "/kml/macras.kml.gz",
                "/kml/closed-trails.kml.gz",
                "/kml/active-obstacles.kml.gz",
                "/kml/polygon_with_hole.kml.gz"
            })
    void testParseKml(final String resourcePath) throws IOException {
        try (final var inputStream =
                new GZIPInputStream(requireNonNull(getClass().getResourceAsStream(resourcePath)))) {
            final var document = assertDoesNotThrow(() -> KmlParser.parse(inputStream));
            assertNotNull(document);
            assertFalse(document.placemarks().isEmpty());
            assertNotNull(document.styles());
            assertNotNull(document.styleMaps());
            for (final var placemark : document.placemarks()) {
                assertNotNull(placemark);
                assertNotNull(placemark.geometry());
                assertFalse(placemark.geometry().isEmpty(), placemark.name() + " is empty.");
                assertTrue(placemark.geometry().isValid());
            }
        }
    }

    @Test
    void preservesStylesAndOptionalPlacemarkProperties() throws IOException {
        final var kml =
                """
                <kml><Document>
                  <Style id="main">
                    <IconStyle><scale>2</scale><Icon><href>icon.png</href></Icon></IconStyle>
                    <LineStyle><color>ff0000ff</color><tileWidth>3</tileWidth></LineStyle>
                  </Style>
                  <StyleMap id="mapped"><Pair><key>normal</key><styleUrl>#main</styleUrl></Pair></StyleMap>
                  <Placemark><name>Test</name><styleUrl>#mapped</styleUrl>
                    <ExtendedData><SchemaData><SimpleData name="kind">road</SimpleData></SchemaData></ExtendedData>
                    <Point><coordinates>8,47</coordinates></Point>
                  </Placemark>
                  <Placemark/>
                </Document></kml>
                """;
        final var document =
                KmlParser.parse(new ByteArrayInputStream(kml.getBytes(StandardCharsets.UTF_8)));
        final var placemarks = document.placemarks().stream().toList();
        final var first = placemarks.getFirst();
        assertEquals("Test", first.name());
        assertEquals("mapped", first.styleId());
        assertEquals("road", first.extendedData().get("kind"));
        assertNotNull(first.geometry());
        assertNull(first.description());
        final var empty = placemarks.getLast();
        assertNull(empty.name());
        assertNull(empty.geometry());
        assertTrue(empty.extendedData().isEmpty());
        final var style = requireNonNull(document.styles().get("main"));
        assertEquals(2.0, requireNonNull(style.iconStyle()).scale());
        assertEquals("icon.png", requireNonNull(requireNonNull(style.iconStyle()).icon()).href());
        assertEquals("ff0000ff", requireNonNull(style.lineStyle()).color());
        assertEquals(3.0, requireNonNull(style.lineStyle()).width());
        assertNull(style.labelStyle());
        assertEquals(
                "main", requireNonNull(document.styleMaps().get("mapped")).map().get("normal"));
    }

    @Test
    void rejectsExternalEntityExpansion(@TempDir final Path tempDir) throws IOException {
        final var secretFile = tempDir.resolve("secret.txt");
        Files.writeString(secretFile, "SENSITIVE_CONTENT", StandardCharsets.UTF_8);
        final var xxeKml =
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE kml [
                  <!ENTITY xxe SYSTEM "%s">
                ]>
                <kml><Document>
                  <Placemark>
                    <name>&xxe;</name>
                    <Point><coordinates>8,47</coordinates></Point>
                  </Placemark>
                </Document></kml>
                """
                        .formatted(secretFile.toUri());

        final var exception = assertThrows(IOException.class, () -> parse(xxeKml));
        final var stackTrace = new StringWriter();
        exception.printStackTrace(new PrintWriter(stackTrace));
        assertFalse(stackTrace.toString().contains("SENSITIVE_CONTENT"));
    }

    @Test
    void doesNotFetchExternalEntity() throws IOException {
        final var requests = new AtomicInteger();
        final var server = startCountingServer(requests);
        try {
            final var xxeKml =
                    """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE kml [
                      <!ENTITY xxe SYSTEM "http://127.0.0.1:%d/xxe">
                    ]>
                    <kml><Document>
                      <Placemark>
                        <name>&xxe;</name>
                        <Point><coordinates>8,47</coordinates></Point>
                      </Placemark>
                    </Document></kml>
                    """
                            .formatted(server.getAddress().getPort());

            assertThrows(IOException.class, () -> parse(xxeKml));
            assertEquals(0, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void doesNotFetchExternalDtd() throws IOException {
        final var requests = new AtomicInteger();
        final var server = startCountingServer(requests);
        try {
            final var externalDtdKml =
                    """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE kml SYSTEM "http://127.0.0.1:%d/external.dtd">
                    <kml><Document>
                      <Placemark>
                        <name>Test</name>
                        <Point><coordinates>8,47</coordinates></Point>
                      </Placemark>
                    </Document></kml>
                    """
                            .formatted(server.getAddress().getPort());

            assertDoesNotThrow(() -> parse(externalDtdKml));
            assertEquals(0, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsInternalEntityExpansion() {
        final var entityExpansionKml =
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE kml [
                  <!ENTITY a "lol">
                  <!ENTITY b "&a;&a;&a;&a;">
                ]>
                <kml><Document>
                  <Placemark>
                    <name>&b;</name>
                    <Point><coordinates>8,47</coordinates></Point>
                  </Placemark>
                </Document></kml>
                """;

        assertThrows(IOException.class, () -> parse(entityExpansionKml));
    }

    @Test
    void parsesFromFilePath(@TempDir final Path tempDir) throws IOException {
        final var kmlFile = tempDir.resolve("sample.kml");
        Files.writeString(
                kmlFile,
                """
                <kml><Document>
                  <Placemark>
                    <name>FromFile</name>
                    <Point><coordinates>8,47</coordinates></Point>
                  </Placemark>
                </Document></kml>
                """,
                StandardCharsets.UTF_8);

        final var document = KmlParser.parse(kmlFile.toString());

        assertEquals(1, document.placemarks().size());
        assertEquals("FromFile", document.placemarks().iterator().next().name());
    }

    private static KmlDocument parse(final String kml) throws IOException {
        return KmlParser.parse(new ByteArrayInputStream(kml.getBytes(StandardCharsets.UTF_8)));
    }

    /** Starts a loopback server that counts every request it receives. */
    private static HttpServer startCountingServer(final AtomicInteger requests) throws IOException {
        final var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/",
                exchange -> {
                    requests.incrementAndGet();
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                });
        server.start();
        return server;
    }
}
