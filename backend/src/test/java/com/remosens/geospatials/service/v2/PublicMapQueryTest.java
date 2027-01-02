package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicMapQueryTest {

    @Test
    void defaultsPageAndSizeAndBlankFilters() {
        PublicMapQuery query = PublicMapQuery.from(
                " ", null, "", "", null, "  ", null, null
        );

        assertEquals(0, query.page());
        assertEquals(20, query.size());
        assertNull(query.accountType());
        assertNull(query.country());
        assertNull(query.state());
        assertNull(query.city());
        assertNull(query.technology());
        assertNull(query.search());
        assertFalse(query.hasFilters());
    }

    @Test
    void parsesCombinedFiltersAndCaseInsensitiveEnums() {
        PublicMapQuery query = PublicMapQuery.from(
                "trainer",
                " India ",
                "Maharashtra",
                "Pune",
                "remote_sensing",
                "  spatial  ",
                "2",
                "100"
        );

        assertEquals(AccountType.TRAINER, query.accountType());
        assertEquals("India", query.country());
        assertEquals("Maharashtra", query.state());
        assertEquals("Pune", query.city());
        assertEquals(Technology.REMOTE_SENSING, query.technology());
        assertEquals("spatial", query.search());
        assertEquals(2, query.page());
        assertEquals(100, query.size());
        assertTrue(query.hasFilters());
    }

    @Test
    void rejectsInvalidEnumValuesAndBounds() {
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from("UNKNOWN", null, null, null, null,
                        null, null, null));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, "MAGIC",
                        null, null, null));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "-1", "20"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "101", "20"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "0", "0"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "0", "101"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, "a".repeat(81), null, null, null,
                        null, "0", "20"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        "a".repeat(101), "0", "20"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "not-a-number", "20"));
        assertThrows(IllegalArgumentException.class, () ->
                PublicMapQuery.from(null, null, null, null, null,
                        null, "0", "20.5"));
    }
}
