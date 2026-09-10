package com.afterglow.service;

import com.afterglow.domain.Attraction;
import com.afterglow.repository.AttractionRepository;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * small_business_attractions.csv(소상공인 카페/드럭스토어/안마·스파 등)와 cultural_space_attractions.csv
 * (서울시 문화시설 오픈데이터)를 attractions에 1회성으로 반영한다. 둘 다 헤더가 동일해서 하나의
 * 서비스로 처리하고, source는 CSV의 source 컬럼 값을 그대로 신뢰한다(파일마다 다른 값이 이미 들어있음).
 *
 * <p>place_id(카카오)/tourism_content_id가 전부 비어있는 소스라 재동기화 매칭 키가 없다 —
 * place_name+address_name 완전일치로만 중복을 걸러낸다({@link AttractionRepository#findByPlaceNameAndAddressName}).
 * category_group_code/collection_types/primary_type/road_address_name/is_na 등 DB에 대응 컬럼이
 * 없는 CSV 컬럼은 읽지 않는다.
 */
@Service
public class AttractionCsvImportService {

    private static final Logger log = LoggerFactory.getLogger(AttractionCsvImportService.class);

    private final AttractionRepository repository;

    public AttractionCsvImportService(AttractionRepository repository) {
        this.repository = repository;
    }

    public ImportResult importFrom(Path csvPath) throws IOException {
        try (InputStream in = Files.newInputStream(csvPath)) {
            return importFrom(in);
        }
    }

    public ImportResult importFrom(InputStream in) throws IOException {
        Instant syncedAt = Instant.now();
        int created = 0;
        int skippedDuplicate = 0;
        int skippedInvalid = 0;

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .build();
        try (Reader reader = CsvImportSupport.bomAwareUtf8Reader(in);
                CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                Attraction attraction = toEntity(record, syncedAt);
                if (attraction == null) {
                    skippedInvalid++;
                    continue;
                }
                boolean duplicate = repository
                        .findByPlaceNameAndAddressName(attraction.getPlaceName(), attraction.getAddressName())
                        .isPresent();
                if (duplicate) {
                    skippedDuplicate++;
                    continue;
                }
                repository.save(attraction);
                created++;
            }
        }
        log.info(
                "관광명소 CSV import 완료: created={}건, skippedDuplicate={}건, skippedInvalid={}건",
                created, skippedDuplicate, skippedInvalid);
        return new ImportResult(created, skippedDuplicate, skippedInvalid, syncedAt);
    }

    private Attraction toEntity(CSVRecord record, Instant syncedAt) {
        String placeName = trimToNull(record, "place_name");
        String addressName = trimToNull(record, "address_name");
        String source = trimToNull(record, "source");
        if (placeName == null || addressName == null || source == null) {
            return null;
        }
        BigDecimal mapX = parseCoordinate(record, "map_x");
        BigDecimal mapY = parseCoordinate(record, "map_y");
        if (mapX == null || mapY == null) {
            return null;
        }
        String categoryName = trimToNull(record, "category_name");
        String imageUrl = trimToNull(record, "image_url");
        String phone = trimToNull(record, "phone");
        String primaryTypeName = trimToNull(record, "primary_type_name");
        Boolean isIndoor = parseBoolean(record, "is_indoor");
        Boolean isHeatSource = parseBoolean(record, "is_heat_source");
        Boolean isMassageSpot = parseBoolean(record, "is_massage_spot");
        Integer walkHard = parseInt(record, "walk_hard");

        Attraction attraction = new Attraction(
                null, null, placeName, categoryName, addressName,
                mapX, mapY, imageUrl, phone, null, source, syncedAt);
        attraction.applyMlTags(primaryTypeName, isIndoor, isHeatSource, isMassageSpot, walkHard);
        return attraction;
    }

    private String trimToNull(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return null;
        }
        String value = record.get(column);
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private BigDecimal parseCoordinate(CSVRecord record, String column) {
        String value = trimToNull(record, column);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Boolean parseBoolean(CSVRecord record, String column) {
        String value = trimToNull(record, column);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase()) {
            case "t", "true" -> Boolean.TRUE;
            case "f", "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    private Integer parseInt(CSVRecord record, String column) {
        String value = trimToNull(record, column);
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record ImportResult(int created, int skippedDuplicate, int skippedInvalid, Instant syncedAt) {
    }
}
