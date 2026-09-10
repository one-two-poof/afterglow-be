package com.afterglow.service;

import com.afterglow.domain.HospitalAccommodation;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.HospitalAccommodationRepository;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
 * 소상공인시장진흥공단 상가업소정보 기반 병원/숙소 CSV(data/small_business_accommodations_hospitals.csv)를
 * hospitals_accommodations에 1회성으로 반영한다. place_id(카카오)/tourism_content_id가 전부 비어있는
 * 소스라 재동기화 매칭 키가 없다 — place_type+place_name+address_name 완전일치로만 중복을 걸러낸다
 * (좌표 근접 매칭은 오탐 위험이 더 크다고 판단해 하지 않는다). road_address_name/category_group_code
 * 등 DB에 대응 컬럼이 없는 CSV 컬럼은 읽지 않는다.
 */
@Service
public class SmallBusinessPlaceImportService {

    private static final Logger log = LoggerFactory.getLogger(SmallBusinessPlaceImportService.class);
    private static final String SOURCE = "SMALL_BUSINESS";

    private final HospitalAccommodationRepository repository;

    public SmallBusinessPlaceImportService(HospitalAccommodationRepository repository) {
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
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
                CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                HospitalAccommodation place = toEntity(record, syncedAt);
                if (place == null) {
                    skippedInvalid++;
                    continue;
                }
                boolean duplicate = repository.existsByPlaceTypeAndPlaceNameAndAddressName(
                        place.getPlaceType(), place.getPlaceName(), place.getAddressName());
                if (duplicate) {
                    skippedDuplicate++;
                    continue;
                }
                repository.save(place);
                created++;
            }
        }
        log.info(
                "소상공인 병원/숙소 CSV import 완료: created={}건, skippedDuplicate={}건, skippedInvalid={}건",
                created, skippedDuplicate, skippedInvalid);
        return new ImportResult(created, skippedDuplicate, skippedInvalid, syncedAt);
    }

    private HospitalAccommodation toEntity(CSVRecord record, Instant syncedAt) {
        String placeName = trimToNull(record, "place_name");
        String addressName = trimToNull(record, "address_name");
        String placeTypeRaw = trimToNull(record, "place_type");
        if (placeName == null || addressName == null || placeTypeRaw == null) {
            return null;
        }
        PlaceType placeType;
        try {
            placeType = PlaceType.valueOf(placeTypeRaw);
        } catch (IllegalArgumentException e) {
            return null;
        }
        BigDecimal mapX = parseCoordinate(record, "map_x");
        BigDecimal mapY = parseCoordinate(record, "map_y");
        if (mapX == null || mapY == null) {
            return null;
        }
        String categoryName = trimToNull(record, "category_name");
        String primaryTypeName = trimToNull(record, "primary_type_name");

        HospitalAccommodation place = new HospitalAccommodation(
                null, null, placeName, categoryName, addressName,
                mapX, mapY, null, null, null, placeType, SOURCE, syncedAt);
        place.applyMlTags(primaryTypeName, null, null);
        return place;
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

    public record ImportResult(int created, int skippedDuplicate, int skippedInvalid, Instant syncedAt) {
    }
}
