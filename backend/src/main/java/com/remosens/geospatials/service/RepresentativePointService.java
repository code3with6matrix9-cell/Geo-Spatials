package com.remosens.geospatials.service;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.CoordinateFilter;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.io.geojson.GeoJsonReader;
import org.locationtech.proj4j.CRSFactory;
import org.locationtech.proj4j.CoordinateReferenceSystem;
import org.locationtech.proj4j.CoordinateTransform;
import org.locationtech.proj4j.CoordinateTransformFactory;
import org.locationtech.proj4j.ProjCoordinate;
import org.springframework.stereotype.Service;

/**
 * Derives an interior representative point from a boundary geometry.
 *
 * <p>The point is computed in an equal-area projected CRS and returned in WGS84
 * EPSG:4326. Containment in the original geometry is verified before rounding.
 * Multipart geometries use the largest polygon component so distant islands never
 * pull the point into the sea.</p>
 */
@Service
public class RepresentativePointService {

    public static final String ALGORITHM = "LARGEST_COMPONENT_INTERIOR_POINT_V1";
    public static final String CRS_WGS84 = "EPSG:4326";
    public static final String CRS_EPSG_6933 = "EPSG:6933";
    public static final String CRS_INDIA_ALBERS = "INDIA_ALBERS_EQUAL_AREA";

    private static final String EPSG_6933_PARAMS =
            "+proj=cea +lat_ts=30 +lon_0=0 +x_0=0 +y_0=0 +datum=WGS84 +units=m +no_defs";
    private static final String INDIA_ALBERS_PARAMS =
            "+proj=aea +lat_1=12.5 +lat_2=26.5 +lat_0=0 +lon_0=80 +x_0=0 +y_0=0 +datum=WGS84 +units=m +no_defs";
    private static final String WGS84_PARAMS =
            "+proj=longlat +datum=WGS84 +no_defs";

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private final GeoJsonReader geoJsonReader = new GeoJsonReader();
    private final CRSFactory crsFactory = new CRSFactory();
    private final CoordinateTransformFactory transformFactory = new CoordinateTransformFactory();

    /** Default calculation CRS. The benchmark compares it with the India Albers alternative. */
    public static final String DEFAULT_CRS = CRS_EPSG_6933;

    public DerivedPoint deriveFromGeoJson(String geoJson) {
        try {
            return derive(geoJsonReader.read(geoJson), DEFAULT_CRS);
        } catch (Exception ex) {
            // Do not echo parser internals or coordinate payloads in an import error.
            throw new IllegalArgumentException("Invalid or unsupported GeoJSON geometry", ex);
        }
    }

    /**
     * Strict validation for imported boundaries. Invalid or self-intersecting
     * geometries, empty geometries, non-polygon types and out-of-range coordinates are
     * rejected instead of being silently repaired.
     */
    public void validateStrict(String geoJson) {
        Geometry geometry;
        try {
            geometry = geoJsonReader.read(geoJson);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid or unsupported GeoJSON geometry", ex);
        }
        if (geometry == null || geometry.isEmpty()) {
            throw new IllegalArgumentException("Geometry is empty");
        }
        if (!(geometry instanceof Polygon) && !(geometry instanceof MultiPolygon)) {
            throw new IllegalArgumentException("Only Polygon and MultiPolygon geometries are supported");
        }
        if (!geometry.isValid()) {
            throw new IllegalArgumentException("Geometry is invalid");
        }
        for (Coordinate coordinate : geometry.getCoordinates()) {
            if (coordinate == null
                    || !Double.isFinite(coordinate.x)
                    || !Double.isFinite(coordinate.y)
                    || coordinate.y < -90
                    || coordinate.y > 90
                    || coordinate.x < -180
                    || coordinate.x > 180) {
                throw new IllegalArgumentException(
                        "Geometry contains a coordinate outside the WGS84 longitude/latitude range");
            }
        }
    }

    public DerivedPoint derive(Geometry geometry, String crsCode) {
        Geometry source = geometry;
        if (source == null || source.isEmpty()) {
            throw new IllegalArgumentException("Geometry is empty");
        }
        if (!source.isValid()) {
            source = GeometryFixer.fix(source);
        }
        if (!source.isValid()) {
            throw new IllegalArgumentException("Geometry is invalid and could not be repaired");
        }

        CoordinateReferenceSystem target = targetCrs(crsCode);
        CoordinateReferenceSystem wgs84 = crsFactory.createFromParameters(CRS_WGS84, WGS84_PARAMS);
        CoordinateTransform forward = transformFactory.createTransform(wgs84, target);
        CoordinateTransform inverse = transformFactory.createTransform(target, wgs84);

        Geometry projected = transform(source, forward);
        Polygon component = largestPolygon(projected);
        if (component == null) {
            throw new IllegalArgumentException("Geometry has no polygon component");
        }

        Point projectedPoint = component.getInteriorPoint();
        Geometry wgsPoint = transform(projectedPoint, inverse);
        Coordinate coordinate = wgsPoint.getCoordinate();
        if (coordinate == null) {
            throw new IllegalStateException("Could not derive a representative point");
        }

        Point rounded = geometryFactory.createPoint(new Coordinate(
                round(coordinate.x), round(coordinate.y)));
        boolean contained = source.covers(rounded);
        if (!contained) {
            // Fall back to a point guaranteed inside the source geometry.
            Point safe = source.getInteriorPoint();
            rounded = geometryFactory.createPoint(new Coordinate(
                    round(safe.getX()), round(safe.getY())));
            contained = source.covers(rounded);
        }

        return new DerivedPoint(
                rounded.getY(),
                rounded.getX(),
                ALGORITHM,
                crsCode,
                contained);
    }

    /** Measures the WGS84 distance between two derivation results, in metres (haversine). */
    public static double distanceMetres(DerivedPoint a, DerivedPoint b) {
        double earthRadius = 6_371_000d;
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double deltaLat = Math.toRadians(b.latitude() - a.latitude());
        double deltaLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                + Math.cos(lat1) * Math.cos(lat2)
                * Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);
        return 2 * earthRadius * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private CoordinateReferenceSystem targetCrs(String crsCode) {
        return switch (crsCode) {
            case CRS_EPSG_6933 -> crsFactory.createFromParameters(CRS_EPSG_6933, EPSG_6933_PARAMS);
            case CRS_INDIA_ALBERS -> crsFactory.createFromParameters(CRS_INDIA_ALBERS, INDIA_ALBERS_PARAMS);
            default -> throw new IllegalArgumentException("Unsupported calculation CRS: " + crsCode);
        };
    }

    private Geometry transform(Geometry geometry, CoordinateTransform transform) {
        Geometry copy = geometry.copy();
        copy.apply((CoordinateFilter) coordinate -> {
            ProjCoordinate source = new ProjCoordinate(coordinate.x, coordinate.y);
            ProjCoordinate target = new ProjCoordinate();
            transform.transform(source, target);
            coordinate.x = target.x;
            coordinate.y = target.y;
        });
        copy.geometryChanged();
        return copy;
    }

    private Polygon largestPolygon(Geometry geometry) {
        Polygon largest = null;
        double largestArea = -1;
        for (int i = 0; i < geometry.getNumGeometries(); i++) {
            Geometry part = geometry.getGeometryN(i);
            Polygon candidate = null;
            if (part instanceof Polygon polygon) {
                candidate = polygon;
            } else if (part instanceof MultiPolygon multi) {
                for (int j = 0; j < multi.getNumGeometries(); j++) {
                    if (multi.getGeometryN(j) instanceof Polygon polygon
                            && polygon.getArea() > largestArea) {
                        largest = polygon;
                        largestArea = polygon.getArea();
                    }
                }
                continue;
            }
            if (candidate != null && candidate.getArea() > largestArea) {
                largest = candidate;
                largestArea = candidate.getArea();
            }
        }
        return largest;
    }

    private static double round(double value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }

    public record DerivedPoint(
            double latitude,
            double longitude,
            String algorithm,
            String crs,
            boolean containmentVerified) {
    }
}
