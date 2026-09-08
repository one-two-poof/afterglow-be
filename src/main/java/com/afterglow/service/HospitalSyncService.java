package com.afterglow.service;

import com.afterglow.domain.HospitalAccommodation;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.HospitalAccommodationRepository;
import com.afterglow.web.dto.MedicalTourismListItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 관광공사 의료관광 목록으로 {@link HospitalAccommodation} 테이블의 HOSPITAL 행만 채운다
 * (ACCOMMODATION 행은 이 서비스가 절대 건드리지 않는다). 범위는 서울 전체.
 *
 * <p>예전엔 카카오 로컬 API로 매칭·보강하고(source=TOURISM_API+KAKAO), 피부시술 키워드
 * (리프팅/보톡스 등)로 서울 25개 구를 훑어 카카오 단독 행(source=KAKAO)까지 만들었으나, 카카오
 * 응답을 저장하면 안 되는 이용정책이 확인돼(devtalk.kakao.com/t/api/150597,
 * {@code .claude/rules/kakao-place-mapping.md} 참고) 전부 제거했다. 이제 관광공사 원본만으로
 * source=TOURISM_API 행을 upsert한다 — skinTreatmentConfidence/Signals는 더 이상 자동으로
 * 채워지지 않고, 과거에 채워진 값만 읽기 전용으로 남는다.
 *
 * <ol>
 *   <li>0단계: 이번 목록에 없는 tourismContentId를 가진 기존 HOSPITAL 행을 정리한다.</li>
 *   <li>1단계: 관광공사 목록을 순회하며 관광공사 원본 데이터만으로 upsert한다.</li>
 * </ol>
 */
@Service
public class HospitalSyncService {

    private static final Logger log = LoggerFactory.getLogger(HospitalSyncService.class);

    private static final String SOURCE_TOURISM_ONLY = "TOURISM_API";

    // 관광공사 기본 언어(ENG)가 아니라 한글로 명시 요청한다.
    private static final String KOREAN_LANG = "KOR";

    // 의료관광 API(langDivCd) 언어 코드. place_translations의 locale("ja"/"en")과는 표기가 다르다.
    private static final String JAPANESE_LANG = "JPN";
    private static final String ENGLISH_LANG = "ENG";

    private final MedicalTourismService medicalTourismService;
    private final HospitalAccommodationRepository hospitalAccommodationRepository;
    private final PlaceTranslationService placeTranslationService;

    public HospitalSyncService(
            MedicalTourismService medicalTourismService,
            HospitalAccommodationRepository hospitalAccommodationRepository,
            PlaceTranslationService placeTranslationService) {
        this.medicalTourismService = medicalTourismService;
        this.hospitalAccommodationRepository = hospitalAccommodationRepository;
        this.placeTranslationService = placeTranslationService;
    }

    @Transactional
    public SyncResult sync() {
        Instant syncedAt = Instant.now();

        List<MedicalTourismListItem> tourismItems = medicalTourismService.listAllSeoul(KOREAN_LANG);
        int pruned = pruneOutOfScope(tourismItems);
        Map<String, String> jaTitles = titleByContentId(JAPANESE_LANG);
        Map<String, String> enTitles = titleByContentId(ENGLISH_LANG);
        TourismPhaseResult tourismPhase = syncFromTourismApi(tourismItems, syncedAt, jaTitles, enTitles);

        log.info(
                "병원 동기화 완료: 범위밖삭제={}, 관광공사={}건 (저장={}, 좌표없음스킵={})",
                pruned, tourismPhase.fetched, tourismPhase.saved, tourismPhase.skippedNoCoords);

        return new SyncResult(pruned, tourismPhase.fetched, tourismPhase.saved, tourismPhase.skippedNoCoords, syncedAt);
    }

    /** ACCOMMODATION 행은 place_type으로 걸러내 절대 건드리지 않는다. */
    private int pruneOutOfScope(List<MedicalTourismListItem> currentTourismItems) {
        Set<String> validTourismContentIds = new HashSet<>();
        for (MedicalTourismListItem item : currentTourismItems) {
            validTourismContentIds.add(item.contentId());
        }

        List<HospitalAccommodation> outOfScope = new ArrayList<>();
        for (HospitalAccommodation place : hospitalAccommodationRepository.findAll()) {
            if (place.getPlaceType() != PlaceType.HOSPITAL) {
                continue; // ACCOMMODATION은 이 동기화 대상이 아니다
            }
            if ("MANUAL".equals(place.getSource())) {
                continue; // 관리 페이지에서 직접 추가한 건 범위와 무관하게 유지
            }
            if (!validTourismContentIds.contains(place.getTourismContentId())) {
                outOfScope.add(place);
            }
        }
        if (!outOfScope.isEmpty()) {
            hospitalAccommodationRepository.deleteAll(outOfScope);
        }
        return outOfScope.size();
    }

    /**
     * place_translations 백필 전용 — 의료관광 목록 API는 langDivCd로 이미 언어별 title을 내려주므로,
     * (TourAPI와 달리) 건별 상세 조회 없이 목록을 언어별로 한 번 더 호출해 contentId→title 맵을 만든다.
     * 실패해도 동기화 본 작업을 막지 않도록 예외를 던지지 않는다.
     */
    private Map<String, String> titleByContentId(String medicalTourismLang) {
        Map<String, String> result = new HashMap<>();
        try {
            for (MedicalTourismListItem item : medicalTourismService.listAllSeoul(medicalTourismLang)) {
                if (StringUtils.hasText(item.contentId()) && StringUtils.hasText(item.title())) {
                    result.put(item.contentId(), item.title());
                }
            }
        } catch (Exception e) {
            log.warn("의료관광 API {} 번역 목록 조회 실패: {}", medicalTourismLang, e.getMessage());
        }
        return result;
    }

    /** contentId가 이번 목록에 있으면 의료관광 API 공식 번역을 적용한다(없으면 백필 스케줄러가 나중에 채움). */
    private void applyMedicalTourismTranslations(
            Long placeId, String contentId, Map<String, String> jaTitles, Map<String, String> enTitles) {
        if (!StringUtils.hasText(contentId)) {
            return;
        }
        placeTranslationService.applyPlaceName(
                PlaceType.HOSPITAL, placeId, "ja", jaTitles.get(contentId), "MEDICALTOURISM_JPN");
        placeTranslationService.applyPlaceName(
                PlaceType.HOSPITAL, placeId, "en", enTitles.get(contentId), "MEDICALTOURISM_ENG");
    }

    private TourismPhaseResult syncFromTourismApi(
            List<MedicalTourismListItem> items, Instant syncedAt, Map<String, String> jaTitles, Map<String, String> enTitles) {
        int saved = 0;
        int skippedNoCoords = 0;

        for (MedicalTourismListItem item : items) {
            String image = firstNonBlank(item.orgImage(), item.thumbImage());
            if (upsertTourismOnly(item, image, syncedAt, jaTitles, enTitles)) {
                saved++;
            } else {
                skippedNoCoords++;
            }
        }
        return new TourismPhaseResult(items.size(), saved, skippedNoCoords);
    }

    /** 좌표가 없으면 스킵하고 false를 반환한다. */
    private boolean upsertTourismOnly(
            MedicalTourismListItem item,
            String image,
            Instant syncedAt,
            Map<String, String> jaTitles,
            Map<String, String> enTitles) {
        BigDecimal mapX = parseOrNull(item.mapX());
        BigDecimal mapY = parseOrNull(item.mapY());
        if (mapX == null || mapY == null) {
            log.info("관광공사 좌표 없음, 스킵: title={}", item.title());
            return false;
        }

        HospitalAccommodation place = hospitalAccommodationRepository.findByTourismContentId(item.contentId()).orElse(null);
        String address = firstNonBlank(item.baseAddr(), item.detailAddr());
        if (place == null) {
            place = hospitalAccommodationRepository.save(new HospitalAccommodation(
                    null,
                    item.contentId(),
                    item.title(),
                    null,
                    address,
                    mapX,
                    mapY,
                    image,
                    item.tel(),
                    null,
                    PlaceType.HOSPITAL,
                    SOURCE_TOURISM_ONLY,
                    syncedAt));
        } else if (!"MANUAL".equals(place.getSource())) {
            place.updateFromSync(
                    item.title(),
                    address,
                    mapX,
                    mapY,
                    image,
                    firstNonBlank(item.tel(), place.getPhone()),
                    SOURCE_TOURISM_ONLY,
                    syncedAt);
        }
        applyMedicalTourismTranslations(place.getId(), item.contentId(), jaTitles, enTitles);
        return true;
    }

    private static BigDecimal parseOrNull(String value) {
        if (!StringUtils.hasText(value)) return null;
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (StringUtils.hasText(a)) return a;
        if (StringUtils.hasText(b)) return b;
        return null;
    }

    private record TourismPhaseResult(int fetched, int saved, int skippedNoCoords) {
    }

    public record SyncResult(
            int prunedOutOfScope,
            int tourismFetched,
            int tourismSaved,
            int skippedNoCoords,
            Instant syncedAt) {
    }
}
