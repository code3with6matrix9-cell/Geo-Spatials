package com.remosens.geospatials.controller;

import com.remosens.geospatials.dto.ConsentConfirmRequest;
import com.remosens.geospatials.dto.ConsentConfirmResponse;
import com.remosens.geospatials.dto.MapAggregatesResponse;
import com.remosens.geospatials.dto.MapFilterOptionsResponse;
import com.remosens.geospatials.service.AggregateMapService;
import com.remosens.geospatials.service.ConsentLinkService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Public, privacy-safe map endpoints. These return only aggregate bands and
 * canonical representative points. No member identifiers or coordinates are exposed.
 */
@RestController
@RequestMapping("/api/v1/map")
@RequiredArgsConstructor
public class PublicMapController {

    private final AggregateMapService aggregateMapService;
    private final ConsentLinkService consentLinkService;

    @GetMapping("/aggregates")
    public MapAggregatesResponse aggregates(
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String level) {

        return aggregateMapService.aggregates(country, state, role, level);
    }

    @GetMapping("/filter-options")
    public MapFilterOptionsResponse filterOptions(
            @RequestParam(required = false) String country) {

        return aggregateMapService.filterOptions(country);
    }

    @PostMapping("/consent-links/confirm")
    public ConsentConfirmResponse confirm(
            @Valid @RequestBody ConsentConfirmRequest request) {

        return consentLinkService.confirm(request.token(), request.policyAccepted(), UUID.randomUUID());
    }
}
