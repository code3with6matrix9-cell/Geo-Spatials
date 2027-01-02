package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;

import java.util.Locale;

/**
 * Validated query for {@code GET /api/v2/map/users}. Parsing and validation
 * happen here so invalid enum values, oversized filters, or unbounded page
 * requests fail with a safe HTTP 400 rather than reaching the database.
 */
public record PublicMapQuery(
        AccountType accountType,
        String country,
        String state,
        String city,
        Technology technology,
        String search,
        int page,
        int size
) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = 100;
    private static final int MAX_FILTER_LENGTH = 80;
    private static final int MAX_SEARCH_LENGTH = 100;

    public static PublicMapQuery from(
            String accountType,
            String country,
            String state,
            String city,
            String technology,
            String search,
            String page,
            String size
    ) {
        AccountType parsedAccountType = parseAccountType(accountType);
        Technology parsedTechnology = parseTechnology(technology);
        String parsedCountry = cleanFilter(country, "country", MAX_FILTER_LENGTH);
        String parsedState = cleanFilter(state, "state", MAX_FILTER_LENGTH);
        String parsedCity = cleanFilter(city, "city", MAX_FILTER_LENGTH);
        String parsedSearch = cleanFilter(search, "search", MAX_SEARCH_LENGTH);
        int parsedPage = parsePage(page);
        int parsedSize = parseSize(size);

        return new PublicMapQuery(
                parsedAccountType,
                parsedCountry,
                parsedState,
                parsedCity,
                parsedTechnology,
                parsedSearch,
                parsedPage,
                parsedSize
        );
    }

    public boolean hasFilters() {
        return accountType != null
                || country != null
                || state != null
                || city != null
                || technology != null
                || search != null;
    }

    private static AccountType parseAccountType(String value) {
        String cleaned = cleanFilter(value, "accountType", 30);
        if (cleaned == null) {
            return null;
        }
        try {
            return AccountType.valueOf(cleaned.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported account type");
        }
    }

    private static Technology parseTechnology(String value) {
        String cleaned = cleanFilter(value, "technology", 30);
        if (cleaned == null) {
            return null;
        }
        try {
            return Technology.valueOf(cleaned.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported technology");
        }
    }

    private static int parsePage(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_PAGE;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid page");
        }
        if (parsed < 0 || parsed > MAX_PAGE) {
            throw new IllegalArgumentException("Page is out of range");
        }
        return parsed;
    }

    private static int parseSize(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_SIZE;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid size");
        }
        if (parsed < 1 || parsed > MAX_SIZE) {
            throw new IllegalArgumentException("Size is out of range");
        }
        return parsed;
    }

    private static String cleanFilter(
            String value,
            String field,
            int maxLength
    ) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + field);
        }
        return trimmed;
    }
}
