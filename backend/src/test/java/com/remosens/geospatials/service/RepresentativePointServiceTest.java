package com.remosens.geospatials.service;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.geojson.GeoJsonReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepresentativePointServiceTest {

    private final RepresentativePointService service = new RepresentativePointService();

    private static final String SQUARE = """
            {"type":"Polygon","coordinates":[[[70,8],[90,8],[90,30],[70,30],[70,8]]]}
            """;

    @Test
    void derivedPointIsInsideTheBoundary() {
        var point = service.deriveFromGeoJson(SQUARE);

        assertTrue(point.containmentVerified());
        assertEquals(RepresentativePointService.ALGORITHM, point.algorithm());
        assertEquals(RepresentativePointService.CRS_EPSG_6933, point.crs());
        assertTrue(point.latitude() > 8 && point.latitude() < 30);
        assertTrue(point.longitude() > 70 && point.longitude() < 90);
    }

    @Test
    void epsg6933AndIndiaAlbersAgreeWithinATolerance() {
        var global = service.deriveFromGeoJson(SQUARE);
        var albers = service.derive(read(SQUARE), RepresentativePointService.CRS_INDIA_ALBERS);

        assertTrue(global.containmentVerified());
        assertTrue(albers.containmentVerified());
        double metres = RepresentativePointService.distanceMetres(global, albers);
        // Both projections are equal-area; for a compact polygon the choice must not
        // move the marker more than a few hundred kilometres.
        assertTrue(metres < 500_000, "CRS disagreement was " + metres + " m");
    }

    @Test
    void multipartGeometryUsesTheLargestComponent() {
        String multipart = """
                {"type":"MultiPolygon","coordinates":[
                  [[[70,8],[90,8],[90,30],[70,30],[70,8]]],
                  [[[100,0],[101,0],[101,1],[100,1],[100,0]]]
                ]}
                """;

        var point = service.deriveFromGeoJson(multipart);

        assertTrue(point.containmentVerified());
        assertTrue(point.longitude() < 95,
                "point should be in the largest component, not the distant island");
    }

    @Test
    void pointIsNotPlacedInsideAHole() {
        String withHole = """
                {"type":"Polygon","coordinates":[
                  [[70,8],[90,8],[90,30],[70,30],[70,8]],
                  [[78,18],[82,18],[82,22],[78,22],[78,18]]
                ]}
                """;

        var point = service.deriveFromGeoJson(withHole);

        assertTrue(point.containmentVerified());
        boolean insideHole = point.longitude() > 78 && point.longitude() < 82
                && point.latitude() > 18 && point.latitude() < 22;
        assertFalse(insideHole, "representative point must not fall inside a hole");
    }

    @Test
    void invalidGeoJsonIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.deriveFromGeoJson("{\"type\":\"NotAGeometry\"}"));
    }

    private static Geometry read(String geoJson) {
        try {
            return new GeoJsonReader().read(geoJson);
        } catch (ParseException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
