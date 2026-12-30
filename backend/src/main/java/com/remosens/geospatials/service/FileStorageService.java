package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.AdminUploadResponse;
import com.remosens.geospatials.dto.GalleryEventResponse;
import com.remosens.geospatials.dto.GalleryEventSummaryResponse;
import com.remosens.geospatials.dto.GalleryFileResponse;
import com.remosens.geospatials.dto.GalleryMediaResponse;
import com.remosens.geospatials.dto.StorageSyncResponse;
import com.remosens.geospatials.entity.GalleryFile;
import com.remosens.geospatials.repository.GalleryFileRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private static final String IMAGE = "IMAGE";
    private static final String DOCUMENT = "DOCUMENT";
    private static final int MAX_IMAGES_PER_EVENT = 500;

    private static final Set<String> IMAGE_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "jfif");
    private static final Set<String> DOCUMENT_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "ods", "zip", "rar", "7z");

    private final GalleryFileRepository repository;

    @Value("${app.storage.location}")
    private String storageLocation;

    private Path storageRoot;

    @PostConstruct
    void initializeStorage() {
        storageRoot = Path.of(storageLocation).toAbsolutePath().normalize();
        try {
            Files.createDirectories(storageRoot.resolve("gallery"));
            Files.createDirectories(storageRoot.resolve("documents"));
            Files.createDirectories(storageRoot.resolve("temp"));
            log.info("Local file storage initialized at {}", storageRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot create storage directory: " + storageRoot, ex);
        }
    }

    @Transactional(readOnly = true)
    public List<GalleryEventResponse> listEvents() {
        List<GalleryFile> images = repository.findByCategoryAndPublicGalleryTrueOrderByEventNameAscCreatedAtDesc(IMAGE);
        List<GalleryFile> documents = repository.findByCategoryOrderByCreatedAtDesc(DOCUMENT);

        Map<String, Long> imageCounts = new HashMap<>();
        Map<String, Long> documentCounts = new HashMap<>();
        Map<String, String> eventNames = new HashMap<>();
        for (GalleryFile file : images) {
            imageCounts.merge(file.getEventSlug(), 1L, Long::sum);
            eventNames.put(file.getEventSlug(), file.getEventName());
        }
        for (GalleryFile file : documents) {
            documentCounts.merge(file.getEventSlug(), 1L, Long::sum);
            eventNames.putIfAbsent(file.getEventSlug(), file.getEventName());
        }

        return eventNames.keySet().stream()
                .filter(slug -> imageCounts.getOrDefault(slug, 0L) > 0)
                .sorted(Comparator.comparing(slug -> eventNames.get(slug).toLowerCase(Locale.ROOT)))
                .map(slug -> new GalleryEventResponse(
                        eventNames.get(slug), slug, slug, imageCounts.getOrDefault(slug, 0L),
                        documentCounts.getOrDefault(slug, 0L), imageCounts.getOrDefault(slug, 0L) > 0))
                .toList();
    }

    @Transactional(readOnly = true)
    public GalleryEventResponse getEvent(String slug) {
        List<GalleryFile> images = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, IMAGE)
                .stream().filter(GalleryFile::isPublicGallery).toList();
        if (images.isEmpty()) return null;
        List<GalleryFile> docs = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, DOCUMENT);
        String name = images.get(0).getEventName();
        return new GalleryEventResponse(name, slug, slug, images.size(), docs.size(), true);
    }

    @Transactional(readOnly = true)
    public GalleryEventSummaryResponse getEventSummary(String slug) {
        GalleryEventResponse event = getEvent(slug);
        if (event == null) return null;
        List<GalleryFile> images = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, IMAGE)
                .stream().filter(GalleryFile::isPublicGallery).toList();
        List<GalleryFile> docs = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, DOCUMENT);
        GalleryFileResponse cover = images.isEmpty() ? null : toResponse(images.get(0));
        return new GalleryEventSummaryResponse(event.name(), slug, slug, cover, images.size(), docs.size(),
                images.size() > MAX_IMAGES_PER_EVENT, !images.isEmpty());
    }

    @Transactional(readOnly = true)
    public GalleryMediaResponse getEventMedia(String slug) {
        GalleryEventResponse event = getEvent(slug);
        if (event == null) return null;
        List<GalleryFile> allImages = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, IMAGE)
                .stream().filter(GalleryFile::isPublicGallery).toList();
        List<GalleryFile> docs = repository.findByEventSlugAndCategoryOrderByCreatedAtDesc(slug, DOCUMENT);
        boolean truncated = allImages.size() > MAX_IMAGES_PER_EVENT;
        List<GalleryFileResponse> images = allImages.stream().limit(MAX_IMAGES_PER_EVENT).map(this::toResponse).toList();
        // Do not expose private document names or IDs through the public Gallery API.
        return new GalleryMediaResponse(images, docs.size(), truncated);
    }

    @Transactional
    public AdminUploadResponse upload(String eventName, List<MultipartFile> files) {
        if (eventName == null || eventName.isBlank() || eventName.trim().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name is required and must be at most 120 characters.");
        }
        if (files == null || files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one file to upload.");
        }

        String safeEventName = eventName.trim();
        String eventSlug = slugify(safeEventName);
        if (eventSlug.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event name must contain letters or numbers.");
        }

        List<GalleryFileResponse> uploaded = new ArrayList<>();
        for (MultipartFile multipartFile : files) {
            if (multipartFile == null || multipartFile.isEmpty()) continue;
            String originalName = cleanOriginalName(multipartFile.getOriginalFilename());
            String extension = extension(originalName);
            String category = IMAGE_EXTENSIONS.contains(extension) ? IMAGE
                    : DOCUMENT_EXTENSIONS.contains(extension) ? DOCUMENT : null;
            if (category == null) {
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "Unsupported file type: " + originalName);
            }

            String topFolder = category.equals(IMAGE) ? "gallery" : "documents";
            String storedName = UUID.randomUUID() + "." + extension;
            Path eventDirectory = storageRoot.resolve(topFolder).resolve(eventSlug).normalize();
            Path destination = eventDirectory.resolve(storedName).normalize();
            if (!destination.startsWith(storageRoot)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid upload path.");
            }

            try {
                Files.createDirectories(eventDirectory);
                multipartFile.transferTo(destination);
            } catch (IOException ex) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Could not save " + originalName + " to server storage.", ex);
            }

            GalleryFile saved = new GalleryFile();
            saved.setEventName(safeEventName);
            saved.setEventSlug(eventSlug);
            saved.setOriginalName(originalName);
            saved.setRelativePath(storageRoot.relativize(destination).toString().replace('\\', '/'));
            saved.setContentType(contentType(extension));
            saved.setFileSize(multipartFile.getSize());
            saved.setCategory(category);
            saved.setPublicGallery(category.equals(IMAGE));
            try {
                uploaded.add(toResponse(repository.save(saved)));
            } catch (RuntimeException ex) {
                try { Files.deleteIfExists(destination); } catch (IOException ignored) { }
                throw ex;
            }
        }

        if (uploaded.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected files were empty.");
        }
        return new AdminUploadResponse(uploaded.size(), uploaded);
    }

    @Transactional
    public StorageSyncResponse syncFilesystem() {
        int scanned = 0;
        int inserted = 0;
        int updated = 0;
        for (String topFolder : List.of("gallery", "documents")) {
            Path base = storageRoot.resolve(topFolder);
            if (!Files.isDirectory(base)) continue;
            try (Stream<Path> stream = Files.walk(base)) {
                for (Path filePath : stream.filter(Files::isRegularFile).toList()) {
                    String extension = extension(filePath.getFileName().toString());
                    String category = IMAGE_EXTENSIONS.contains(extension) ? IMAGE
                            : DOCUMENT_EXTENSIONS.contains(extension) ? DOCUMENT : null;
                    if (category == null) continue;

                    Path relative = storageRoot.relativize(filePath.normalize());
                    String relativePath = relative.toString().replace('\\', '/');
                    String[] parts = relativePath.split("/");
                    if (parts.length < 3) continue;
                    String folderName = parts[1];
                    String eventSlug = slugify(folderName);
                    if (eventSlug.isBlank()) continue;
                    String eventName = humanize(folderName);
                    String mime = contentType(extension);
                    long size = Files.size(filePath);
                    scanned++;

                    GalleryFile existing = repository.findByRelativePath(relativePath).orElse(null);
                    if (existing == null) {
                        GalleryFile entry = new GalleryFile();
                        entry.setEventName(eventName);
                        entry.setEventSlug(eventSlug);
                        entry.setOriginalName(filePath.getFileName().toString());
                        entry.setRelativePath(relativePath);
                        entry.setContentType(mime);
                        entry.setFileSize(size);
                        entry.setCategory(category);
                        entry.setPublicGallery(topFolder.equals("gallery") && category.equals(IMAGE));
                        repository.save(entry);
                        inserted++;
                    } else {
                        existing.setFileSize(size);
                        existing.setContentType(mime);
                        existing.setCategory(category);
                        existing.setPublicGallery(topFolder.equals("gallery") && category.equals(IMAGE));
                        repository.save(existing);
                        updated++;
                    }
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Could not scan storage directory " + base, ex);
            }
        }
        return new StorageSyncResponse(scanned, inserted, updated);
    }

    @Transactional(readOnly = true)
    public StoredImage openPublicImage(UUID id) {
        GalleryFile file = repository.findByIdAndPublicGalleryTrueAndCategory(id, IMAGE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found."));
        Path target = resolveSafePath(file.getRelativePath());
        if (!Files.isRegularFile(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image file is missing from server storage.");
        }
        return new StoredImage(file, target);
    }

    @Transactional
    public void deleteFile(UUID id) {
        GalleryFile file = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found."));
        Path path = resolveSafePath(file.getRelativePath());
        try { Files.deleteIfExists(path); }
        catch (IOException ex) { throw new IllegalStateException("Could not delete stored file.", ex); }
        repository.delete(file);
    }

    private Path resolveSafePath(String relativePath) {
        Path target = storageRoot.resolve(relativePath).normalize();
        if (!target.startsWith(storageRoot)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file path.");
        }
        return target;
    }

    private GalleryFileResponse toResponse(GalleryFile file) {
        return new GalleryFileResponse(file.getId().toString(), file.getOriginalName(),
                file.getId().toString(), file.getContentType(), file.getFileSize(), file.getCreatedAt());
    }

    private static String cleanOriginalName(String name) {
        String cleaned = StringUtils.cleanPath(name == null ? "upload" : name).replace('\\', '/');
        cleaned = cleaned.substring(cleaned.lastIndexOf('/') + 1);
        if (cleaned.isBlank() || cleaned.equals(".") || cleaned.equals("..") || cleaned.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name.");
        }
        return cleaned;
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String contentType(String extension) {
        return switch (extension) {
            case "jpg", "jpeg", "jfif" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            case "avif" -> "image/avif";
            case "bmp" -> "image/bmp";
            case "pdf" -> "application/pdf";
            case "txt" -> "text/plain";
            case "csv" -> "text/csv";
            default -> "application/octet-stream";
        };
    }

    private static String slugify(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return normalized.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private static String humanize(String value) {
        String cleaned = value.replace('-', ' ').replace('_', ' ').trim();
        String[] words = cleaned.split("\\s+");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (word.isBlank()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(word.substring(0, 1).toUpperCase(Locale.ROOT));
            if (word.length() > 1) result.append(word.substring(1));
        }
        return result.toString();
    }

    public record StoredImage(GalleryFile metadata, Path path) {}
}
