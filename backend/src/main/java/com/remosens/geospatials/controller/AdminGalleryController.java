package com.remosens.geospatials.controller;

import com.remosens.geospatials.dto.AdminUploadResponse;
import com.remosens.geospatials.dto.StorageSyncResponse;
import com.remosens.geospatials.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/gallery")
@RequiredArgsConstructor
public class AdminGalleryController {

    private final FileStorageService storageService;

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUploadResponse upload(
            @RequestParam String eventName,
            @RequestParam("files") List<MultipartFile> files) {
        return storageService.upload(eventName, files);
    }

    /** Import files copied to the VPS through SFTP/FileZilla into the PostgreSQL index. */
    @PostMapping("/sync")
    public StorageSyncResponse sync() {
        return storageService.syncFilesystem();
    }

    @DeleteMapping("/files/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        storageService.deleteFile(id);
    }
}
