package ch.uetlib.geo.tile.availability.debug;

import ch.uetlib.geo.coordinate.constants.CoordinateSystem;
import ch.uetlib.geo.coordinate.constants.CoordinateSystems;
import ch.uetlib.geo.coordinate.util.JtsUtil;
import ch.uetlib.geo.tile.availability.Tav;
import ch.uetlib.geo.tile.availability.node.InternalNode;
import ch.uetlib.geo.tile.availability.node.LeafNode;
import ch.uetlib.geo.tile.availability.node.TavNode;

import org.apache.commons.io.file.PathUtils;
import org.geotools.api.data.SimpleFeatureWriter;
import org.geotools.api.feature.simple.SimpleFeatureType;
import org.geotools.data.DefaultTransaction;
import org.geotools.feature.simple.SimpleFeatureTypeBuilder;
import org.geotools.geometry.jts.ReferencedEnvelope;
import org.geotools.geopkg.FeatureEntry;
import org.geotools.geopkg.GeoPackage;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Polygon;

import java.io.IOException;
import java.nio.file.Path;

public final class TavDebugExporter {

    private final Tav tav;
    private final CoordinateSystem<?> coordinateSystem;

    public TavDebugExporter(final Tav tav) {
        this.tav = tav;
        coordinateSystem = CoordinateSystems.forSrid(tav.getSrid());
    }

    public static void export(final Tav tav, final Path path) throws IOException {
        new TavDebugExporter(tav).export(path);
    }

    /** Creates a GeoPackage containing node types and presence. */
    public void export(final Path path) throws IOException {
        final var entry = new FeatureEntry();
        entry.setBounds(coordinateSystem.bounds());
        entry.setSrid(coordinateSystem.srid());
        if (path.toFile().exists()) {
            PathUtils.delete(path);
        }
        try (final var geoPackage = new GeoPackage(path.toFile())) {
            geoPackage.init();
            geoPackage.create(entry, createFeatureSchema());
            try (final var transaction = new DefaultTransaction()) {
                try (final var writer = geoPackage.writer(entry, true, null, transaction)) {
                    writeNode(tav.getRoot(), writer, 0, 0, 0);
                }
                transaction.commit();
            }
        }
    }

    private SimpleFeatureType createFeatureSchema() {
        final var type = new SimpleFeatureTypeBuilder().crs(coordinateSystem.crs());
        type.setName("tav_terminal_nodes");
        type.add("geom", Polygon.class);
        type.add("z", Integer.class);
        type.add("x", Integer.class);
        type.add("y", Integer.class);
        type.add("maxzoom", Integer.class);
        type.add("present", Boolean.class);
        type.add("internal", Boolean.class);
        return type.buildFeatureType();
    }

    private void writeNode(
            final @Nullable TavNode node,
            final SimpleFeatureWriter writer,
            final int z,
            final int x,
            final int y)
            throws IOException {
        if (node == null) {
            return;
        }
        switch (node) {
            case final LeafNode leaf -> writeTile(writer, z, x, y, leaf.getMaxZoom(), true, false);
            case final InternalNode internal -> {
                writeTile(writer, z, x, y, z, internal.getPresent(), true);
                writeNode(internal.getTopLeft(), writer, z + 1, x * 2, y * 2);
                writeNode(internal.getTopRight(), writer, z + 1, x * 2 + 1, y * 2);
                writeNode(internal.getBottomLeft(), writer, z + 1, x * 2, y * 2 + 1);
                writeNode(internal.getBottomRight(), writer, z + 1, x * 2 + 1, y * 2 + 1);
            }
            default -> throw new IllegalArgumentException("Unknown node: " + node);
        }
    }

    private void writeTile(
            final SimpleFeatureWriter writer,
            final int z,
            final int x,
            final int y,
            final int maxZoom,
            final boolean present,
            final boolean internal)
            throws IOException {
        final var feature = writer.next();
        feature.setAttribute("geom", createTileGeometry(z, x, y));
        feature.setAttribute("z", z);
        feature.setAttribute("x", x);
        feature.setAttribute("y", y);
        feature.setAttribute("maxzoom", maxZoom);
        feature.setAttribute("present", present);
        feature.setAttribute("internal", internal);
        writer.write();
    }

    private Geometry createTileGeometry(final int z, final int x, final int y) {
        final var tiles = Math.scalb(1.0, z);
        final var bounds = coordinateSystem.bounds();
        final var width = bounds.getWidth() / tiles;
        final var height = bounds.getHeight() / tiles;
        final var left = bounds.getMinX() + x * width;
        final var top = bounds.getMaxY() - y * height;
        return JtsUtil.toGeometry(
                new ReferencedEnvelope(
                        left, left + width, top - height, top, coordinateSystem.crs()));
    }
}
