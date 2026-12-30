package com.remosens.geospatials.dto;

import java.util.UUID;

public record MatchCandidateReviewRequest(boolean approve, String reviewer) {
}
