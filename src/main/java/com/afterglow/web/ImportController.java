package com.afterglow.web;

import com.afterglow.service.SmallBusinessPlaceImportService;
import com.afterglow.web.dto.ImportResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 관리자 전용 1회성 데이터 import 수동 트리거. 서버 파일시스템에 있는 CSV를 읽어 DB에 반영하는
 * 구조라(업로드 API 아님) 실행 전 대상 CSV를 서버에 먼저 올려둬야 한다.
 */
@RestController
@RequestMapping("/api/admin/import")
@Tag(name = "Import", description = "관리자 전용 1회성 데이터 import 수동 트리거")
public class ImportController {

    private final SmallBusinessPlaceImportService smallBusinessPlaceImportService;

    public ImportController(SmallBusinessPlaceImportService smallBusinessPlaceImportService) {
        this.smallBusinessPlaceImportService = smallBusinessPlaceImportService;
    }

    @Operation(
            summary = "소상공인 병원/숙소 CSV import 수동 트리거",
            description = "서버 파일시스템의 소상공인시장진흥공단 병원/숙소 CSV(csvPath)를 읽어 "
                    + "hospitals_accommodations에 반영한다. place_name+address_name 완전일치 행은 건너뛴다.")
    @PostMapping("/small-business-places")
    public ImportResultResponse importSmallBusinessPlaces(
            @RequestParam(defaultValue = "data/small_business_accommodations_hospitals.csv") String csvPath) {
        try {
            return ImportResultResponse.from(smallBusinessPlaceImportService.importFrom(Path.of(csvPath)));
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "CSV 파일을 읽을 수 없습니다: " + csvPath + " (" + e.getMessage() + ")");
        }
    }
}
