package com.afterglow.web;

import com.afterglow.service.AttractionCsvImportService;
import com.afterglow.service.CulturalSpaceDetailImportService;
import com.afterglow.service.SmallBusinessPlaceImportService;
import com.afterglow.web.dto.ImportResultResponse;
import com.afterglow.web.dto.PlaceDetailImportResultResponse;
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
    private final AttractionCsvImportService attractionCsvImportService;
    private final CulturalSpaceDetailImportService culturalSpaceDetailImportService;

    public ImportController(
            SmallBusinessPlaceImportService smallBusinessPlaceImportService,
            AttractionCsvImportService attractionCsvImportService,
            CulturalSpaceDetailImportService culturalSpaceDetailImportService) {
        this.smallBusinessPlaceImportService = smallBusinessPlaceImportService;
        this.attractionCsvImportService = attractionCsvImportService;
        this.culturalSpaceDetailImportService = culturalSpaceDetailImportService;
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

    @Operation(
            summary = "관광명소 CSV import 수동 트리거",
            description = "소상공인(small_business_attractions.csv)/서울시 문화시설(cultural_space_attractions.csv) "
                    + "등 헤더가 같은 attractions CSV(csvPath)를 읽어 attractions에 반영한다. "
                    + "place_name+address_name 완전일치 행은 건너뛴다.")
    @PostMapping("/attractions")
    public ImportResultResponse importAttractions(@RequestParam String csvPath) {
        try {
            return ImportResultResponse.from(attractionCsvImportService.importFrom(Path.of(csvPath)));
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "CSV 파일을 읽을 수 없습니다: " + csvPath + " (" + e.getMessage() + ")");
        }
    }

    @Operation(
            summary = "서울시 문화시설 상세정보 CSV import 수동 트리거",
            description = "cultural_space_details.csv(detailsCsvPath)를 cultural_space_attractions.csv"
                    + "(attractionsCsvPath, place_id 조인키 해석용)와 함께 읽어 place_details에 반영한다. "
                    + "attractions CSV가 먼저(또는 이미) import돼 있어야 한다.")
    @PostMapping("/cultural-space-details")
    public PlaceDetailImportResultResponse importCulturalSpaceDetails(
            @RequestParam String attractionsCsvPath, @RequestParam String detailsCsvPath) {
        try {
            return PlaceDetailImportResultResponse.from(culturalSpaceDetailImportService.importFrom(
                    Path.of(attractionsCsvPath), Path.of(detailsCsvPath)));
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "CSV 파일을 읽을 수 없습니다: " + e.getMessage());
        }
    }
}
