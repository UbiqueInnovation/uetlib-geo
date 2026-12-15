package ch.uetlib.geo.tile.availability.pmtiles;

import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.uetlib.geo.tile.availability.debug.TavDebugExporter;
import ch.uetlib.geo.tile.availability.io.Tav1Decoder;
import ch.uetlib.geo.tile.availability.io.Tav1Encoder;
import ch.uetlib.geo.tile.availability.utils.Tav1Compatibility;

import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

class RemotePMTilesGeoPackageTest {
    @ParameterizedTest
    @ValueSource(
            strings = {
                "swissaltiregio.pmtiles",
                "dem-max.pmtiles",
                "division_labels.pmtiles",
                "fluid_base.pmtiles",
                "fluid_lookup.pmtiles",
                "hachures.pmtiles",
                "hillshading.pmtiles",
                "hillshading_fluid.pmtiles",
                "horizon.pmtiles",
                "location_lookup.pmtiles",
                "natural-earth.pmtiles",
                "ocean.pmtiles",
                "ocean_fluid.pmtiles",
                "smart-drawing.pmtiles",
                "base.pmtiles",
                "landcover_preview.pmtiles",
                "landcover.pmtiles",
            })
    @EnabledIfSystemProperty(named = "integration-tests", matches = "true")
    void exportsFluidBaseAvailability(final String fileName) throws Exception {
        logger.debug("Exporting availability for {}", fileName);
        final var uri = URI.create("https://tile-storage-dev.openmobilemaps.io/v1/" + fileName);
        final var tav = new PmTilesTavBuilder(new PMTilesIndexUrlReader(uri), 3857).build();

        final var tavBytes = Tav1Encoder.encode(Tav1Compatibility.convert(tav));
        logger.debug("TAV for {}: {}", fileName, FileUtils.byteCountToDisplaySize(tavBytes.length));

        final var directory = Path.of("target", "tav-gpkg-test");
        Files.createDirectories(directory);
        final var output = directory.resolve(fileName + ".gpkg").toAbsolutePath();
        if (tav.getHasMissingInternal()) {
            // TAV1 files can not encode missing internal nodes. Output additional debug file
            // containing tiles declared by tav file
            final var tavV1 = directory.resolve(fileName + "-tav-v1.gpkg").toAbsolutePath();
            TavDebugExporter.export(Tav1Decoder.decode(tavBytes), tavV1);
        }
        assertTrue(Files.size(output) > 0);
        logger.debug("TAV GeoPackage for {}: {}", fileName, output);
    }

    private static final Logger logger = LoggerFactory.getLogger(RemotePMTilesGeoPackageTest.class);
}
