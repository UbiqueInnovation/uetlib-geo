package ch.uetlib.geo.coordinate.constants;

import static ch.uetlib.core.utils.DoubleUtils.nullIfNaN;

import static org.locationtech.jts.geom.Coordinate.NULL_ORDINATE;

import ch.uetlib.geo.coordinate.models.*;

import org.geotools.api.referencing.crs.CoordinateReferenceSystem;
import org.locationtech.jts.geom.Coordinate;

import java.util.Collection;
import java.util.Set;
import java.util.function.Predicate;

public final class CoordinateSystems {

    private CoordinateSystems() {}

    public static final CoordinateSystem<WGS84Coordinate> WGS84 =
            new CoordinateSystem<>(
                    4326,
                    c ->
                            new org.locationtech.jts.geom.Coordinate(
                                    c.longitude(),
                                    c.latitude(),
                                    c.optionalElevation().orElse(NULL_ORDINATE)),
                    c -> new WGS84Coordinate(c.y, c.x, nullIfNaN(c.getZ())),
                    new WGS84Coordinate(-90, -180),
                    new WGS84Coordinate(90, 180));

    /**
     * bounds equal to the min/max available coordinates with tiles on <a
     * href="https://map.geo.admin.ch/">map.geo.admin.ch</a>
     */
    public static final CoordinateSystem<LV95Coordinate> LV95 =
            new CoordinateSystem<>(
                    2056,
                    c ->
                            new org.locationtech.jts.geom.Coordinate(
                                    c.east(),
                                    c.north(),
                                    c.optionalElevation().orElse(NULL_ORDINATE)),
                    c -> new LV95Coordinate(c.x, c.y, nullIfNaN(c.getZ())),
                    new LV95Coordinate(2_420_000.0, 1_000_000.0),
                    new LV95Coordinate(2_900_000.0, 1_350_000.0));

    /**
     * bounds equal to the min/max available coordinates with tiles on <a
     * href="https://map.geo.admin.ch/">map.geo.admin.ch</a>
     */
    public static final CoordinateSystem<LV03Coordinate> LV03 =
            new CoordinateSystem<>(
                    21781,
                    c ->
                            new org.locationtech.jts.geom.Coordinate(
                                    c.east(),
                                    c.north(),
                                    c.optionalElevation().orElse(NULL_ORDINATE)),
                    c -> new LV03Coordinate(c.x, c.y, nullIfNaN(c.getZ())),
                    new LV03Coordinate(420_000.0, 0.0),
                    new LV03Coordinate(900_000.0, 350_000.0));

    // See https://schemas.opengis.net/wmts/1.0/profiles/wmts-simple/wmtsTileMatrixSet.json
    private static final double WEB_MERCATOR_MAX_EXTENT = 20_037_508.3427892;
    public static final CoordinateSystem<WebMercatorCoordinate> WEB_MERCATOR =
            new CoordinateSystem<>(
                    3857,
                    c -> new Coordinate(c.x(), c.y(), c.optionalElevation().orElse(NULL_ORDINATE)),
                    c -> new WebMercatorCoordinate(c.x, c.y, nullIfNaN(c.getZ())),
                    new WebMercatorCoordinate(-WEB_MERCATOR_MAX_EXTENT, -WEB_MERCATOR_MAX_EXTENT),
                    new WebMercatorCoordinate(WEB_MERCATOR_MAX_EXTENT, WEB_MERCATOR_MAX_EXTENT));

    public static final CoordinateSystem<UTM32Coordinate> UTM32 =
            new CoordinateSystem<>(
                    25832,
                    c ->
                            new org.locationtech.jts.geom.Coordinate(
                                    c.east(),
                                    c.north(),
                                    c.optionalElevation().orElse(NULL_ORDINATE)),
                    c -> new UTM32Coordinate(c.x, c.y, nullIfNaN(c.getZ())),
                    new UTM32Coordinate(-1877994.66, 3638086.74),
                    new UTM32Coordinate(3473041.38, 9494203.2));

    private static final Collection<CoordinateSystem<?>> ALL =
            Set.of(LV95, LV03, WGS84, WEB_MERCATOR, UTM32);

    @SuppressWarnings("java:S1452")
    public static CoordinateSystem<?> forCrs(final CoordinateReferenceSystem crs) {
        return forPredicate(cs -> cs.crs().equals(crs));
    }

    public static <C extends ch.uetlib.geo.coordinate.models.Coordinate>
            CoordinateSystem<C> forClass(final Class<C> cls) {
        //noinspection unchecked
        return (CoordinateSystem<C>) forPredicate(c -> c.coordinateClass().equals(cls));
    }

    @SuppressWarnings("java:S1452")
    public static CoordinateSystem<?> forSrid(final int srid) {
        return forPredicate(cs -> srid == cs.srid());
    }

    @SuppressWarnings("java:S1452") // No way of knowing the generic type here
    public static CoordinateSystem<?> forPredicate(final Predicate<CoordinateSystem<?>> predicate) {
        return ALL.stream().filter(predicate).findFirst().orElseThrow();
    }
}
