package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.MapCategory;
import com.remosens.geospatials.repository.AggregateCountRow;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Converts exact eligible counts into privacy-safe count bands.
 *
 * <p>Rules:</p>
 * <ul>
 *   <li>Minimum cohort is 5.</li>
 *   <li>Bands are {@code 5-9}, {@code 10-24}, {@code 25-49}, {@code 50-99}, {@code 100+}.</li>
 *   <li>All filters are applied before suppression.</li>
 *   <li>A role category is released only when both the category and its complement
 *       in the same bucket are at least 5.</li>
 *   <li>Country totals are suppressed when subtracting the released state totals would
 *       leave a residual of 1-4 members (overlapping-query differencing protection).</li>
 *   <li>State buckets below the threshold are suppressed rather than rolled up, so a
 *       rollup cannot be differenced against a suppressed state.</li>
 * </ul>
 *
 * <p>Thresholds and bands reduce but do not eliminate re-identification risk. See the
 * implementation documentation for the residual limitations.</p>
 */
@Component
public class AggregatePrivacyService {

    public static final int MIN_COHORT = 5;
    public static final String LEVEL_COUNTRY = "COUNTRY";
    public static final String LEVEL_STATE = "STATE";

    private static final List<String> ROLE_ORDER =
            List.of("LEARNER", "EXPERT", "PARTNER", "ORGANISATION");

    public PrivacyResult suppress(
            List<AggregateCountRow> rows,
            String countryFilter,
            String stateFilter,
            String roleFilter,
            String requestedLevel) {

        String role = normalizeRole(roleFilter);
        String level = resolveLevel(requestedLevel, countryFilter);
        List<AggregateCountRow> filtered = filterRows(rows, countryFilter, stateFilter);

        if (LEVEL_STATE.equals(level)) {
            return stateLevel(filtered, role);
        }
        return countryLevel(filtered, role);
    }

    /** Count band for an exact count, or {@code null} when below the minimum cohort. */
    public static String band(long count) {
        if (count < MIN_COHORT) {
            return null;
        }
        if (count <= 9) {
            return "5-9";
        }
        if (count <= 24) {
            return "10-24";
        }
        if (count <= 49) {
            return "25-49";
        }
        if (count <= 99) {
            return "50-99";
        }
        return "100+";
    }

    private PrivacyResult countryLevel(List<AggregateCountRow> rows, String roleFilter) {
        Map<UUID, Bucket> buckets = new LinkedHashMap<>();
        for (AggregateCountRow row : rows) {
            buckets.computeIfAbsent(row.getCountryId(),
                    id -> new Bucket(
                            new BucketKey(id, row.getCountryIso2(), row.getCountryName(), null, null, null)))
                    .add(row.getRole(), row.getTotal());
        }

        // State totals per country, used for residual differencing protection.
        Map<UUID, Long> stateTotals = new LinkedHashMap<>();
        Map<UUID, Long> stateReturnedTotals = new LinkedHashMap<>();
        for (AggregateCountRow row : rows) {
            if (row.getStateId() == null) {
                continue;
            }
            stateTotals.merge(row.getCountryId(), row.getTotal(), Long::sum);
            if (row.getTotal() >= MIN_COHORT) {
                stateReturnedTotals.merge(row.getCountryId(), row.getTotal(), Long::sum);
            }
        }

        List<PrivacyBucket> out = new ArrayList<>();
        int belowThreshold = 0;

        for (Bucket bucket : buckets.values()) {
            long total = bucket.total();
            if (total < MIN_COHORT) {
                belowThreshold++;
                continue;
            }

            // Residual with no state assignment must not be 1-4.
            long noStateResidual = total - stateTotals.getOrDefault(bucket.key.countryId, 0L);
            if (noStateResidual > 0 && noStateResidual < MIN_COHORT) {
                belowThreshold++;
                continue;
            }

            // Residual after subtracting state buckets that would be released must not be 1-4.
            long hiddenResidual = total - stateReturnedTotals.getOrDefault(bucket.key.countryId, 0L);
            if (hiddenResidual > 0 && hiddenResidual < MIN_COHORT) {
                belowThreshold++;
                continue;
            }

            if (roleFilter != null) {
                long roleCount = bucket.count(roleFilter);
                long complement = total - roleCount;
                if (roleCount < MIN_COHORT || complement < MIN_COHORT) {
                    belowThreshold++;
                    continue;
                }
                out.add(new PrivacyBucket(
                        bucket.key.countryCode,
                        bucket.key.countryName,
                        null,
                        null,
                        band(roleCount),
                        List.of(new MapCategory(roleFilter, band(roleCount)))));
                continue;
            }

            out.add(new PrivacyBucket(
                    bucket.key.countryCode,
                    bucket.key.countryName,
                    null,
                    null,
                    band(total),
                    categories(bucket, total)));
        }

        out.sort(Comparator.comparing(PrivacyBucket::countryName, String.CASE_INSENSITIVE_ORDER));
        return new PrivacyResult(out, belowThreshold, false);
    }

    private PrivacyResult stateLevel(List<AggregateCountRow> rows, String roleFilter) {
        Map<UUID, Bucket> buckets = new LinkedHashMap<>();
        for (AggregateCountRow row : rows) {
            if (row.getStateId() == null) {
                continue;
            }
            buckets.computeIfAbsent(row.getStateId(),
                    id -> new Bucket(new BucketKey(
                            row.getCountryId(),
                            row.getCountryIso2(),
                            row.getCountryName(),
                            id,
                            row.getStateCode(),
                            row.getStateName())))
                    .add(row.getRole(), row.getTotal());
        }

        List<PrivacyBucket> out = new ArrayList<>();
        int belowThreshold = 0;

        for (Bucket bucket : buckets.values()) {
            long total = bucket.total();
            if (total < MIN_COHORT) {
                belowThreshold++;
                continue;
            }

            if (roleFilter != null) {
                long roleCount = bucket.count(roleFilter);
                long complement = total - roleCount;
                if (roleCount < MIN_COHORT || complement < MIN_COHORT) {
                    belowThreshold++;
                    continue;
                }
                out.add(new PrivacyBucket(
                        bucket.key.countryCode,
                        bucket.key.countryName,
                        bucket.key.stateCode,
                        bucket.key.stateName,
                        band(roleCount),
                        List.of(new MapCategory(roleFilter, band(roleCount)))));
                continue;
            }

            out.add(new PrivacyBucket(
                    bucket.key.countryCode,
                    bucket.key.countryName,
                    bucket.key.stateCode,
                    bucket.key.stateName,
                    band(total),
                    categories(bucket, total)));
        }

        out.sort(Comparator
                .comparing(PrivacyBucket::countryName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(PrivacyBucket::stateName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return new PrivacyResult(out, belowThreshold, false);
    }

    private List<MapCategory> categories(Bucket bucket, long total) {
        // A bucket below 10 cannot have a category and a complement both >= 5.
        if (total < MIN_COHORT * 2) {
            return List.of();
        }
        List<MapCategory> categories = new ArrayList<>();
        for (String role : ROLE_ORDER) {
            long count = bucket.count(role);
            long complement = total - count;
            if (count >= MIN_COHORT && complement >= MIN_COHORT) {
                categories.add(new MapCategory(role, band(count)));
            }
        }
        return categories;
    }

    private List<AggregateCountRow> filterRows(
            List<AggregateCountRow> rows,
            String countryFilter,
            String stateFilter) {

        String country = normalize(countryFilter);
        String state = normalize(stateFilter);
        List<AggregateCountRow> filtered = new ArrayList<>();
        for (AggregateCountRow row : rows) {
            if (country != null
                    && !country.equals(normalize(row.getCountryIso2()))
                    && !country.equals(normalize(row.getCountryName()))) {
                continue;
            }
            if (state != null
                    && !state.equals(normalize(row.getStateCode()))
                    && !state.equals(normalize(row.getStateName()))) {
                continue;
            }
            filtered.add(row);
        }
        return filtered;
    }

    private String resolveLevel(String requestedLevel, String countryFilter) {
        if (requestedLevel != null && !requestedLevel.isBlank()) {
            String level = requestedLevel.trim().toUpperCase(Locale.ROOT);
            if (!LEVEL_COUNTRY.equals(level) && !LEVEL_STATE.equals(level)) {
                throw new IllegalArgumentException("level must be COUNTRY or STATE");
            }
            return level;
        }
        return countryFilter != null && !countryFilter.isBlank() ? LEVEL_STATE : LEVEL_COUNTRY;
    }

    private String normalizeRole(String roleFilter) {
        if (roleFilter == null || roleFilter.isBlank()) {
            return null;
        }
        String role = roleFilter.trim().toUpperCase(Locale.ROOT);
        if (!ROLE_ORDER.contains(role)) {
            throw new IllegalArgumentException("role must be one of " + ROLE_ORDER);
        }
        return role;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    private record BucketKey(
            UUID countryId,
            String countryCode,
            String countryName,
            UUID stateId,
            String stateCode,
            String stateName) {
    }

    private static final class Bucket {
        private final BucketKey key;
        private final Map<String, Long> counts = new LinkedHashMap<>();

        private Bucket(BucketKey key) {
            this.key = key;
        }

        private void add(String role, long count) {
            counts.merge(role, count, Long::sum);
        }

        private long count(String role) {
            return counts.getOrDefault(role, 0L);
        }

        private long total() {
            return counts.values().stream().mapToLong(Long::longValue).sum();
        }
    }

    public record PrivacyBucket(
            String countryCode,
            String countryName,
            String stateCode,
            String stateName,
            String countBand,
            List<MapCategory> categories) {

        public PrivacyBucket {
            categories = categories == null ? List.of() : List.copyOf(categories);
        }
    }

    public record PrivacyResult(List<PrivacyBucket> buckets, int belowThreshold, boolean fallbackApplied) {
        public PrivacyResult {
            buckets = buckets == null ? List.of() : List.copyOf(buckets);
        }
    }
}
