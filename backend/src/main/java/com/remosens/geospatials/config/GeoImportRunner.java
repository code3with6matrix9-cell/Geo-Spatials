package com.remosens.geospatials.config;

import com.remosens.geospatials.service.GeoImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Optional startup import of a local, already-approved GeoJSON boundary artifact.
 * Disabled by default. It never downloads data and never imports member data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.map.import.enabled", havingValue = "true")
public class GeoImportRunner implements ApplicationRunner {

    private final GeoImportService geoImportService;

    @Value("${app.map.import.file:}")
    private String file;

    @Value("${app.map.import.provider:geoBoundaries}")
    private String provider;

    @Value("${app.map.import.dataset:IND-ADM1}")
    private String dataset;

    @Value("${app.map.import.version:unknown}")
    private String version;

    @Value("${app.map.import.country-iso2:IN}")
    private String countryIso2;

    @Value("${app.map.import.checksum-sha256:}")
    private String checksumSha256;

    @Value("${app.map.import.license-id:}")
    private String licenseId;

    @Value("${app.map.import.license-url:}")
    private String licenseUrl;

    @Value("${app.map.import.attribution:}")
    private String attribution;

    @Value("${app.map.import.artifact-url:}")
    private String artifactUrl;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (file == null || file.isBlank()) {
            log.warn("app.map.import.enabled=true but app.map.import.file is blank; skipping import.");
            return;
        }

        Path path = Path.of(file);
        if (!Files.isReadable(path)) {
            log.warn("GeoJSON import file is not readable: {}", path);
            return;
        }

        GeoImportService.ImportMetadata metadata = new GeoImportService.ImportMetadata(
                provider,
                dataset,
                version,
                null,
                licenseId,
                licenseUrl,
                attribution,
                artifactUrl,
                countryIso2,
                checksumSha256,
                "Startup import");

        try (InputStream input = Files.newInputStream(path)) {
            GeoImportService.ImportResult result = geoImportService.importGeoJson(metadata, input);
            log.info("Imported geography: countries={}, states={}, skipped={}, release={}",
                    result.countriesImported(),
                    result.statesImported(),
                    result.skippedFeatures(),
                    result.sourceReleaseId());
        }
    }
}
