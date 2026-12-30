package com.remosens.geospatials.dto;

import java.time.Instant;

public record GalleryFileResponse(
        String id,
        String name,
        String path,
        String contentType,
        long size,
        Instant createdAt
) {}
