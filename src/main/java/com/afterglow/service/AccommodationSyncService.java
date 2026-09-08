package com.afterglow.service;

import com.afterglow.domain.HospitalAccommodation;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.HospitalAccommodationRepository;
import com.afterglow.web.dto.TourApiListItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 관광공사 TourAPI 4.0(KorService2, contentTypeId=32 숙박) 서울 전체 목록으로 {@link HospitalAccommodation}
 * 테이블의 ACCOMMODATION 행을 채운다.
 *
 * <p>예전엔 카카오 로컬 API(AD5 숙박 카테고리)로 매칭·보강하고(source=TOURISM_API+KAKAO), TourAPI
 * 목록과 무관하게 카카오 AD5 그룹코드로 서울 25개 구를 스윕해 카카오 단독 행(source=KAKAO)까지
 * 만들었으나, 카카오 응답을 저장하면 안 되는 이용정책이 확인돼(devtalk.kakao.com/t/api/150597,
 * {@code .claude/rules/kakao-place-mapping.md} 참고) 전부 제거했다. 이제 관광공사 원본만으로
 * source=TOURISM_API 행을 upsert한다.
 */
@Service
public class AccommodationSyncService {

    private static final Logger log = LoggerFactory.getLogger(AccommodationSyncService.class);

    private static final int ACCOMMODATION_CONTENT_TYPE_ID = 32;
    private static final String SOURCE_TOURISM_ONLY = "TOURISM_API";

    private final TourApiService tourApiService;
    private final HospitalAccommodationRepository hospitalAccommodationRepository;
    private final PlaceTranslationService placeTranslationService;

    public AccommodationSyncService(
            TourApiService tourApiService,
            HospitalAccommodationRepository hospitalAccommodationRepository,
            PlaceTranslationService placeTranslationService) {
        this.tourApiService = tourApiService;
        this.hospitalAccommodationRepository = hospitalAccommodationRepository;
        this.placeTranslationService = placeTranslationService;
    }

    @Transactional
    public SyncResult sync() {
        Instant syncedAt = Instant.now();
        List<TourApiListItem> items = tourApiService.listSeoulByContentType(ACCOMMODATION_CONTENT_TYPE_ID);
        // 같은 목록을 언어별로 한 번 더 조회해 contentId→title 맵을 미리 만들어 둔다(건별 API 호출 방지).
        Map<String, String> jaTitles = tourApiService.titleByContentId(ACCOMMODATION_CONTENT_TYPE_ID, "ja");
        Map<String, String> enTitles = tourApiService.titleByContentId(ACCOMMODATION_CONTENT_TYPE_ID, "en");

        int saved = 0;
        int skippedNoCoords = 0;

        for (TourApiListItem item : items) {
            if (upsertTourismOnly(item, syncedAt, jaTitles, enTitles)) {
                saved++;
            } else {
                skippedNoCoords++;
            }
        }

        log.info("숙소 동기화 완료: 관광공사={}건 (저장={}, 좌표없음스킵={})", items.size(), saved, skippedNoCoords);

        return new SyncResult(items.size(), saved, skippedNoCoords, syncedAt);
    }

    /** contentId가 이번 목록에 있으면 TourAPI 공식 번역을 적용한다(자리만 만들고, 없으면 백필 스케줄러가 나중에 채움). */
    private void applyTourApiTranslations(
            Long placeId, String contentId, Map<String, String> jaTitles, Map<String, String> enTitles) {
        if (contentId == null || contentId.isBlank()) {
            return;
        }
        placeTranslationService.applyPlaceName(PlaceType.ACCOMMODATION, placeId, "ja", jaTitles.get(contentId), "TOURAPI_JPN");
        placeTranslationService.applyPlaceName(PlaceType.ACCOMMODATION, placeId, "en", enTitles.get(contentId), "TOURAPI_ENG");
    }

    /** 좌표가 없으면 스킵하고 false를 반환한다. */
    private boolean upsertTourismOnly(
            TourApiListItem item, Instant syncedAt, Map<String, String> jaTitles, Map<String, String> enTitles) {
        BigDecimal mapX = parseOrNull(item.mapX());
        BigDecimal mapY = parseOrNull(item.mapY());
        if (mapX == null || mapY == null) {
            log.info("관광공사 좌표 없음, 스킵: title={}", item.title());
            return false;
        }

        String address = firstNonBlank(item.addr1(), item.addr2());
        HospitalAccommodation place = hospitalAccommodationRepository.findByTourismContentId(item.contentId()).orElse(null);
        if (place == null) {
            place = hospitalAccommodationRepository.save(new HospitalAccommodation(
                    null,
                    item.contentId(),
                    item.title(),
                    "숙박",
                    address,
                    mapX,
                    mapY,
                    firstNonBlank(item.firstImage(), null),
                    item.tel(),
                    null,
                    PlaceType.ACCOMMODATION,
                    SOURCE_TOURISM_ONLY,
                    syncedAt));
        } else if (!"MANUAL".equals(place.getSource())) {
            place.updateFromSync(
                    item.title(),
                    address,
                    mapX,
                    mapY,
                    firstNonBlank(item.firstImage(), null),
                    firstNonBlank(item.tel(), place.getPhone()),
                    SOURCE_TOURISM_ONLY,
                    syncedAt);
        }
        applyTourApiTranslations(place.getId(), item.contentId(), jaTitles, enTitles);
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

    public record SyncResult(int tourismFetched, int tourismSaved, int skippedNoCoords, Instant syncedAt) {
    }
}
