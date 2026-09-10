package com.afterglow.web.dto;

import com.afterglow.service.AttractionCsvImportService;
import com.afterglow.service.SmallBusinessPlaceImportService;
import java.time.Instant;

public record ImportResultResponse(int created, int skippedDuplicate, int skippedInvalid, Instant syncedAt) {

    public static ImportResultResponse from(SmallBusinessPlaceImportService.ImportResult result) {
        return new ImportResultResponse(
                result.created(), result.skippedDuplicate(), result.skippedInvalid(), result.syncedAt());
    }

    public static ImportResultResponse from(AttractionCsvImportService.ImportResult result) {
        return new ImportResultResponse(
                result.created(), result.skippedDuplicate(), result.skippedInvalid(), result.syncedAt());
    }
}
