package com.remosens.geospatials.dto;

import java.util.List;

public record GalleryMediaResponse(
        List<GalleryFileResponse> images,
        long documentCount,
        boolean truncated
) {}
