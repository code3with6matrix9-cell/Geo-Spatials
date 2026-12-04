package com.remosens.geospatials.dto;

public record GalleryEventSummaryResponse(
        String name,
        String slug,
        String path,
        GalleryFileResponse cover,
        long imageCount,
        long documentCount,
        boolean truncated,
        boolean hasImages
) {}
