package com.remosens.geospatials.dto;

import java.util.List;

public record AdminUploadResponse(int uploadedCount, List<GalleryFileResponse> files) {}
