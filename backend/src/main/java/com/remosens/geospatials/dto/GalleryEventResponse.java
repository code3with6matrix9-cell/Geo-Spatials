package com.remosens.geospatials.dto;

public record GalleryEventResponse(
        String name,
        String slug,
        String path,
        long imageCount,
        long documentCount,
        boolean hasImages
) {}
