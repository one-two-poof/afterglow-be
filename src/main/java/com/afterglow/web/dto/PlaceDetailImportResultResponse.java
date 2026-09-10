package com.afterglow.web.dto;

import com.afterglow.service.CulturalSpaceDetailImportService;

public record PlaceDetailImportResultResponse(
        int applied, int skippedAlreadyFilled, int skippedNotFound, int skippedInvalid) {

    public static PlaceDetailImportResultResponse from(CulturalSpaceDetailImportService.ImportResult result) {
        return new PlaceDetailImportResultResponse(
                result.applied(), result.skippedAlreadyFilled(), result.skippedNotFound(), result.skippedInvalid());
    }
}
