package com.remosens.geospatials.controller;

import com.remosens.geospatials.dto.GalleryEventResponse;
import com.remosens.geospatials.dto.GalleryEventSummaryResponse;
import com.remosens.geospatials.dto.GalleryMediaResponse;
import com.remosens.geospatials.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gallery")
@RequiredArgsConstructor
public class GalleryController {

    private final FileStorageService storageService;

    @GetMapping("/events")
    public List<GalleryEventResponse> events() {
        return storageService.listEvents();
    }

    @GetMapping("/events/{slug}")
    public GalleryEventResponse event(@PathVariable String slug) {
        GalleryEventResponse response = storageService.getEvent(slug);
        if (response == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found.");
        return response;
    }

    @GetMapping("/events/{slug}/summary")
    public GalleryEventSummaryResponse summary(@PathVariable String slug) {
        GalleryEventSummaryResponse response = storageService.getEventSummary(slug);
        if (response == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found.");
        return response;
    }

    @GetMapping("/events/{slug}/files")
    public GalleryMediaResponse files(@PathVariable String slug) {
        GalleryMediaResponse response = storageService.getEventMedia(slug);
        if (response == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found.");
        return response;
    }

    @GetMapping("/files/{id}")
    public ResponseEntity<Resource> image(@PathVariable UUID id) {
        FileStorageService.StoredImage stored = storageService.openPublicImage(id);
        MediaType mediaType = MediaType.parseMediaType(stored.metadata().getContentType());
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(stored.metadata().getOriginalName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(stored.metadata().getFileSize())
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(24)).cachePublic())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(stored.path()));
    }
}
