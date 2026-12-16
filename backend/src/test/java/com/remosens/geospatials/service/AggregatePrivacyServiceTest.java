package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.MapCategory;
import com.remosens.geospatials.repository.AggregateCountRow;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AggregatePrivacyServiceTest {

    private final AggregatePrivacyService service = new AggregatePrivacyService();

    private static final UUID IN = UUID.randomUUID();
    private static final UUID US = UUID.randomUUID();
    private static final UUID UP = UUID.randomUUID();
    private static final UUID MH = UUID.randomUUID();

    @Test
    void bandBoundariesAreExact() {
        assertNull(AggregatePrivacyService.band(0));
        assertNull(AggregatePrivacyService.band(4));
        assertEquals("5-9", AggregatePrivacyService.band(5));
        assertEquals("5-9", AggregatePrivacyService.band(9));
        assertEquals("10-24", AggregatePrivacyService.band(10));
        assertEquals("10-24", AggregatePrivacyService.band(24));
        assertEquals("25-49", AggregatePrivacyService.band(25));
        assertEquals("25-49", AggregatePrivacyService.band(49));
        assertEquals("50-99", AggregatePrivacyService.band(50));
        assertEquals("50-99", AggregatePrivacyService.band(99));
        assertEquals("100+", AggregatePrivacyService.band(100));
    }

    @Test
    void countryBelowThresholdIsSuppressed() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", null, null, null, "LEARNER", 4)),
                null, null, null, "COUNTRY");

        assertTrue(result.buckets().isEmpty());
        assertEquals(1, result.belowThreshold());
    }

    @Test
    void stateBelowThresholdIsSuppressedWhileSafeStateIsReturned() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 3),
                row(IN, "IN", "India", MH, "MH", "Maharashtra", "LEARNER", 6)),
                "IN", null, null, "STATE");

        assertEquals(1, result.buckets().size());
        assertEquals("MH", result.buckets().get(0).stateCode());
        assertEquals("5-9", result.buckets().get(0).countBand());
    }

    @Test
    void roleCategoryRequiresACompliantComplement() {
        // Total 10, learner 7 means only 3 others; the learner category must not be released.
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 7),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 3)),
                "IN", "UP", null, "STATE");

        assertEquals(1, result.buckets().size());
        assertEquals("10-24", result.buckets().get(0).countBand());
        assertTrue(result.buckets().get(0).categories().isEmpty());
    }

    @Test
    void roleCategoryIsReleasedWhenComplementIsSafe() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 6),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 6)),
                "IN", "UP", null, "STATE");

        assertEquals(1, result.buckets().size());
        List<MapCategory> categories = result.buckets().get(0).categories();
        assertEquals(2, categories.size());
        assertTrue(categories.stream().allMatch(category -> "5-9".equals(category.countBand())));
    }

    @Test
    void roleFilterIsSuppressedWhenComplementIsBelowThreshold() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 7),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 3)),
                "IN", "UP", "LEARNER", "STATE");

        assertTrue(result.buckets().isEmpty());
        assertEquals(1, result.belowThreshold());
    }

    @Test
    void roleFilterIsReturnedWhenComplementIsSafe() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 6),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 6)),
                "IN", "UP", "LEARNER", "STATE");

        assertEquals(1, result.buckets().size());
        assertEquals("5-9", result.buckets().get(0).countBand());
        assertEquals("LEARNER", result.buckets().get(0).categories().get(0).role());
    }

    @Test
    void countryResidualDifferencingIsSuppressed() {
        // Country total is the sum of its state rows: 8 + 2 = 10. Only the 8-member
        // state would be released, leaving a residual of 2, so the country total is
        // suppressed to prevent subtracting the released state from the country total.
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 8),
                row(IN, "IN", "India", MH, "MH", "Maharashtra", "LEARNER", 2)),
                null, null, null, "COUNTRY");

        assertTrue(result.buckets().isEmpty());
        assertEquals(1, result.belowThreshold());
    }

    @Test
    void countryWithoutStateAssignmentIsSuppressedWhenResidualIsSmall() {
        // Country 10, state 7, 3 members without a state -> residual 3.
        var result = service.suppress(List.of(
                row(IN, "IN", "India", null, null, null, "LEARNER", 3),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 7)),
                null, null, null, "COUNTRY");

        assertTrue(result.buckets().isEmpty());
        assertEquals(1, result.belowThreshold());
    }

    @Test
    void repeatedCountryStateAndRoleFiltersDoNotReleaseTheSuppressedCohort() {
        List<AggregateCountRow> rows = List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 4),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 3),
                row(IN, "IN", "India", MH, "MH", "Maharashtra", "LEARNER", 6),
                row(IN, "IN", "India", MH, "MH", "Maharashtra", "EXPERT", 6),
                row(US, "US", "United States", null, null, null, "LEARNER", 8),
                row(US, "US", "United States", null, null, null, "EXPERT", 8));

        List<AggregatePrivacyService.PrivacyResult> responses = List.of(
                service.suppress(rows, null, null, null, "COUNTRY"),
                service.suppress(rows, "IN", null, null, "STATE"),
                service.suppress(rows, "IN", "UP", null, "STATE"),
                service.suppress(rows, "IN", null, "LEARNER", "STATE"),
                service.suppress(rows, "IN", "UP", "LEARNER", "STATE"),
                service.suppress(rows, "IN", "UP", "EXPERT", "STATE"),
                service.suppress(rows, "IN", "MH", "LEARNER", "STATE"));

        assertTrue(responses.stream()
                .flatMap(result -> result.buckets().stream())
                .noneMatch(bucket -> "UP".equals(bucket.stateCode())
                        && bucket.categories().stream()
                        .anyMatch(category -> "LEARNER".equals(category.role()))));
        assertEquals(1, responses.get(2).buckets().size());
        assertTrue(responses.get(2).buckets().get(0).categories().isEmpty());
        assertTrue(responses.get(4).buckets().isEmpty());
        assertTrue(responses.get(5).buckets().isEmpty());
        assertTrue(responses.stream()
                .flatMap(result -> result.buckets().stream())
                .allMatch(bucket -> bucket.countBand() == null
                        || List.of("5-9", "10-24", "25-49", "50-99", "100+")
                        .contains(bucket.countBand())));
    }

    @Test
    void filtersAreAppliedBeforeThreshold() {
        var result = service.suppress(List.of(
                row(IN, "IN", "India", null, null, null, "LEARNER", 4),
                row(US, "US", "United States", null, null, null, "LEARNER", 20)),
                "IN", null, null, "COUNTRY");

        assertTrue(result.buckets().isEmpty());
    }

    @Test
    void adjacentBandsCannotBeNarrowedByRoleDifference() {
        // Total 10, learner 5, expert 5: both categories have a safe complement.
        var result = service.suppress(List.of(
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "LEARNER", 5),
                row(IN, "IN", "India", UP, "UP", "Uttar Pradesh", "EXPERT", 5)),
                "IN", "UP", null, "STATE");

        assertEquals(1, result.buckets().size());
        assertEquals("10-24", result.buckets().get(0).countBand());
        assertEquals(2, result.buckets().get(0).categories().size());
    }

    @Test
    void invalidRoleIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.suppress(List.of(), null, null, "ADMIN", "COUNTRY"));
    }

    @Test
    void invalidLevelIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.suppress(List.of(), null, null, null, "CITY"));
    }

    private static AggregateCountRow row(
            UUID countryId,
            String countryIso2,
            String countryName,
            UUID stateId,
            String stateCode,
            String stateName,
            String role,
            long total) {

        return new TestRow(countryId, countryIso2, countryName, stateId, stateCode, stateName, role, total);
    }

    private record TestRow(
            UUID countryId,
            String countryIso2,
            String countryName,
            UUID stateId,
            String stateCode,
            String stateName,
            String role,
            long total) implements AggregateCountRow {

        @Override
        public UUID getCountryId() {
            return countryId;
        }

        @Override
        public String getCountryIso2() {
            return countryIso2;
        }

        @Override
        public String getCountryName() {
            return countryName;
        }

        @Override
        public UUID getStateId() {
            return stateId;
        }

        @Override
        public String getStateCode() {
            return stateCode;
        }

        @Override
        public String getStateName() {
            return stateName;
        }

        @Override
        public String getRole() {
            return role;
        }

        @Override
        public long getTotal() {
            return total;
        }
    }
}
