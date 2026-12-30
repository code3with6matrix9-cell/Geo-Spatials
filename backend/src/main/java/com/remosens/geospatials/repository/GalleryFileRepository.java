package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GalleryFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GalleryFileRepository extends JpaRepository<GalleryFile, UUID> {
    List<GalleryFile> findByCategoryAndPublicGalleryTrueOrderByEventNameAscCreatedAtDesc(String category);
    List<GalleryFile> findByCategoryOrderByCreatedAtDesc(String category);
    List<GalleryFile> findByEventSlugAndCategoryOrderByCreatedAtDesc(String eventSlug, String category);
    List<GalleryFile> findByEventSlugOrderByCreatedAtDesc(String eventSlug);
    Optional<GalleryFile> findByRelativePath(String relativePath);
    Optional<GalleryFile> findByIdAndPublicGalleryTrueAndCategory(UUID id, String category);
}
