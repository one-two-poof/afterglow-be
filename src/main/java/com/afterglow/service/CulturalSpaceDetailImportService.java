package com.afterglow.service;

import com.afterglow.domain.Attraction;
import com.afterglow.domain.PlaceDetail;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.AttractionRepository;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * cultural_space_details.csv(서울시 문화시설 오픈데이터의 홈페이지/관람시간/관람료/휴관일/객석수/
 * 기타사항/시설소개)를 place_details에 반영한다.
 *
 * <p>이 CSV의 place_id는 카카오/DB place_id가 아니라 cultural_space_attractions.csv와만 통하는
 * 자체 조인키다(둘 다 서울시 문화시설 오픈데이터를 같은 기준으로 나눈 파일이라 1:1로 대응함,
 * {@code .claude/rules} 문서에 없는 이 프로젝트 한정 규칙). 그래서 attractions CSV를 다시 읽어
 * "CSV place_id → (place_name, address_name)"를 먼저 만들고, 그 이름+주소로
 * {@link AttractionRepository#findByPlaceNameAndAddressName}을 조회해 실제 attractions.id를
 * 찾는다 — attractions CSV가 먼저(또는 이미) import돼 있어야 한다.
 */
@Service
public class CulturalSpaceDetailImportService {

    private static final Logger log = LoggerFactory.getLogger(CulturalSpaceDetailImportService.class);
    private static final String SOURCE = "SEOUL_CULTURAL_SPACE";

    private final AttractionRepository attractionRepository;
    private final PlaceDetailService placeDetailService;

    public CulturalSpaceDetailImportService(
            AttractionRepository attractionRepository, PlaceDetailService placeDetailService) {
        this.attractionRepository = attractionRepository;
        this.placeDetailService = placeDetailService;
    }

    public ImportResult importFrom(Path attractionsCsvPath, Path detailsCsvPath) throws IOException {
        Map<String, String[]> csvPlaceIdToNameAddress = readNameAddressIndex(attractionsCsvPath);

        int applied = 0;
        int skippedAlreadyFilled = 0;
        int skippedNotFound = 0;
        int skippedInvalid = 0;

        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
        try (InputStream in = Files.newInputStream(detailsCsvPath);
                Reader reader = CsvImportSupport.bomAwareUtf8Reader(in);
                CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                String csvPlaceId = trimToNull(record, "place_id");
                String overview = trimToNull(record, "시설소개");
                if (csvPlaceId == null || overview == null) {
                    skippedInvalid++;
                    continue;
                }
                String[] nameAddress = csvPlaceIdToNameAddress.get(csvPlaceId);
                if (nameAddress == null) {
                    skippedNotFound++;
                    continue;
                }
                Optional<Attraction> attraction =
                        attractionRepository.findByPlaceNameAndAddressName(nameAddress[0], nameAddress[1]);
                if (attraction.isEmpty()) {
                    skippedNotFound++;
                    continue;
                }
                Long attractionId = attraction.get().getId();
                boolean alreadyFilled = placeDetailService.find(PlaceType.ATTRACTION, attractionId)
                        .map(PlaceDetail::isFilled)
                        .orElse(false);
                if (alreadyFilled) {
                    skippedAlreadyFilled++;
                    continue;
                }
                placeDetailService.applyDetail(
                        PlaceType.ATTRACTION, attractionId, overview, null, buildExtraInfo(record), SOURCE);
                applied++;
            }
        }
        log.info(
                "문화시설 상세정보 CSV import 완료: applied={}건, skippedAlreadyFilled={}건, "
                        + "skippedNotFound={}건, skippedInvalid={}건",
                applied, skippedAlreadyFilled, skippedNotFound, skippedInvalid);
        return new ImportResult(applied, skippedAlreadyFilled, skippedNotFound, skippedInvalid);
    }

    private Map<String, String[]> readNameAddressIndex(Path attractionsCsvPath) throws IOException {
        Map<String, String[]> index = new HashMap<>();
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
        try (InputStream in = Files.newInputStream(attractionsCsvPath);
                Reader reader = CsvImportSupport.bomAwareUtf8Reader(in);
                CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                String csvPlaceId = trimToNull(record, "place_id");
                String placeName = trimToNull(record, "place_name");
                String addressName = trimToNull(record, "address_name");
                if (csvPlaceId == null || placeName == null || addressName == null) {
                    continue;
                }
                index.put(csvPlaceId, new String[] {placeName, addressName});
            }
        }
        return index;
    }

    private Map<String, String> buildExtraInfo(CSVRecord record) {
        Map<String, String> extraInfo = new LinkedHashMap<>();
        putIfPresent(extraInfo, "homepage", record, "홈페이지");
        putIfPresent(extraInfo, "useTime", record, "관람시간");
        putIfPresent(extraInfo, "useFee", record, "관람료");
        putIfPresent(extraInfo, "restDate", record, "휴관일");
        putIfPresent(extraInfo, "seatCount", record, "객석수");
        putIfPresent(extraInfo, "etc", record, "기타사항");
        return extraInfo.isEmpty() ? null : extraInfo;
    }

    private void putIfPresent(Map<String, String> map, String key, CSVRecord record, String column) {
        String value = trimToNull(record, column);
        if (value != null) {
            map.put(key, value);
        }
    }

    private String trimToNull(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return null;
        }
        String value = record.get(column);
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record ImportResult(int applied, int skippedAlreadyFilled, int skippedNotFound, int skippedInvalid) {
    }
}
