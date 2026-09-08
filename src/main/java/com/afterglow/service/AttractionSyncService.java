package com.afterglow.service;

import com.afterglow.domain.Attraction;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.AttractionRepository;
import com.afterglow.web.dto.TourApiListItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 관광공사 TourAPI 4.0(KorService2) 서울 전체 목록(관광지/문화시설/쇼핑)으로 {@link Attraction}
 * 테이블을 채운다.
 *
 * <p>예전엔 카카오 로컬 API로 매칭·보강하고(source=TOURISM_API+KAKAO), TourAPI에 없는 유형
 * (카페·드럭스토어·백화점·쇼핑몰·찜질방·안마/스파 등)을 카카오 카테고리 그룹(CE7/CT1/AT4)·키워드로
 * 서울 25개 구를 스윕해 카카오 단독 행(source=KAKAO)까지 만들었으나, 카카오 응답을 저장하면 안 되는
 * 이용정책이 확인돼(devtalk.kakao.com/t/api/150597, {@code .claude/rules/kakao-place-mapping.md}
 * 참고) 전부 제거했다. 이제 관광공사 원본만으로 source=TOURISM_API 행을 upsert한다 — 카카오로만
 * 발견되던 유형(카페 등)은 더 이상 새로 채워지지 않는다.
 *
 * <p>category_name은 {@link TourApiCategoryService}로 cat1/cat2/cat3 코드를 이름으로 풀어
 * ">" 구분 계층 텍스트로 채운다.
 */
@Service
public class AttractionSyncService {

    private static final Logger log = LoggerFactory.getLogger(AttractionSyncService.class);

    private static final String SOURCE_TOURISM_ONLY = "TOURISM_API";

    private static final List<CategoryConfig> CATEGORIES = List.of(
            new CategoryConfig(12, "관광지"),
            new CategoryConfig(14, "문화시설"),
            new CategoryConfig(38, "쇼핑"));

    private final TourApiService tourApiService;
    private final TourApiCategoryService tourApiCategoryService;
    private final AttractionRepository attractionRepository;
    private final PlaceTranslationService placeTranslationService;
    private final PlaceDetailService placeDetailService;

    public AttractionSyncService(
            TourApiService tourApiService,
            TourApiCategoryService tourApiCategoryService,
            AttractionRepository attractionRepository,
            PlaceTranslationService placeTranslationService,
            PlaceDetailService placeDetailService) {
        this.tourApiService = tourApiService;
        this.tourApiCategoryService = tourApiCategoryService;
        this.attractionRepository = attractionRepository;
        this.placeTranslationService = placeTranslationService;
        this.placeDetailService = placeDetailService;
    }

    @Transactional
    public SyncResult sync() {
        Instant syncedAt = Instant.now();
        List<CategoryResult> results = new ArrayList<>();

        for (CategoryConfig category : CATEGORIES) {
            results.add(syncCategory(category, syncedAt));
        }

        log.info("관광명소 동기화 완료: {}", results);
        return new SyncResult(results, syncedAt);
    }

    private CategoryResult syncCategory(CategoryConfig category, Instant syncedAt) {
        List<TourApiListItem> items = tourApiService.listSeoulByContentType(category.contentTypeId());
        // 같은 목록을 언어별로 한 번 더 조회해 contentId→title 맵을 미리 만들어 둔다(건별 API 호출 방지).
        Map<String, String> jaTitles = tourApiService.titleByContentId(category.contentTypeId(), "ja");
        Map<String, String> enTitles = tourApiService.titleByContentId(category.contentTypeId(), "en");

        int saved = 0;
        int skippedNoCoords = 0;

        for (TourApiListItem item : items) {
            if (upsertTourismOnly(item, category, syncedAt, jaTitles, enTitles)) {
                saved++;
            } else {
                skippedNoCoords++;
            }
        }

        return new CategoryResult(category.contentTypeId(), category.label(), items.size(), saved, skippedNoCoords);
    }

    /** contentId가 이번 목록에 있으면 TourAPI 공식 번역을 적용한다(자리만 만들고, 없으면 백필 스케줄러가 나중에 채움). */
    private void applyTourApiTranslations(
            Long attractionId, String contentId, Map<String, String> jaTitles, Map<String, String> enTitles) {
        if (contentId == null || contentId.isBlank()) {
            return;
        }
        placeTranslationService.applyPlaceName(PlaceType.ATTRACTION, attractionId, "ja", jaTitles.get(contentId), "TOURAPI_JPN");
        placeTranslationService.applyPlaceName(PlaceType.ATTRACTION, attractionId, "en", enTitles.get(contentId), "TOURAPI_ENG");
    }

    /** 좌표가 없으면 스킵하고 false를 반환한다. */
    private boolean upsertTourismOnly(
            TourApiListItem item,
            CategoryConfig category,
            Instant syncedAt,
            Map<String, String> jaTitles,
            Map<String, String> enTitles) {
        BigDecimal mapX = parseOrNull(item.mapX());
        BigDecimal mapY = parseOrNull(item.mapY());
        if (mapX == null || mapY == null) {
            log.info("관광공사 좌표 없음, 스킵: category={}, title={}", category.label(), item.title());
            return false;
        }

        String address = firstNonBlank(item.addr1(), item.addr2());
        String hierarchicalCategoryName = firstNonBlank(
                tourApiCategoryService.resolveHierarchy(item.cat1(), item.cat2(), item.cat3()), category.label());
        Attraction attraction = attractionRepository.findByTourismContentId(item.contentId()).orElse(null);
        if (attraction == null) {
            attraction = new Attraction(
                    null,
                    item.contentId(),
                    item.title(),
                    hierarchicalCategoryName,
                    address,
                    mapX,
                    mapY,
                    firstNonBlank(item.firstImage(), null),
                    item.tel(),
                    null,
                    SOURCE_TOURISM_ONLY,
                    syncedAt);
            attraction.applyMlTags(category.label(), null, null, null, null);
        } else if (!"MANUAL".equals(attraction.getSource())) {
            attraction.updateFromSync(
                    item.title(),
                    address,
                    mapX,
                    mapY,
                    firstNonBlank(item.firstImage(), null),
                    firstNonBlank(item.tel(), attraction.getPhone()),
                    category.label(),
                    SOURCE_TOURISM_ONLY,
                    syncedAt);
        }
        applyWalkConstraintsIfMissing(attraction, category);
        attraction = attractionRepository.save(attraction);
        applyTourApiTranslations(attraction.getId(), item.contentId(), jaTitles, enTitles);
        placeDetailService.recordContentTypeId(PlaceType.ATTRACTION, attraction.getId(), category.contentTypeId());
        return true;
    }

    /**
     * is_indoor 등 도보 제약 태그는 이미 값이 채워진 행(non-null)은 절대 건드리지 않고,
     * 아직 한 번도 분류되지 않은 행(null)에만 contentTypeId+텍스트 키워드 기반 규칙으로 채운다.
     */
    private void applyWalkConstraintsIfMissing(Attraction attraction, CategoryConfig category) {
        if (attraction.getIsIndoor() != null) {
            return;
        }
        WalkTags tags = classifyWalkTags(category.contentTypeId(), attraction.getPlaceName(), attraction.getCategoryName());
        attraction.applyWalkConstraints(tags.isIndoor(), tags.isHeatSource(), tags.isMassageSpot(), tags.walkHard());
    }

    /**
     * TourAPI 응답엔 실내 여부·찜질방 여부 같은 값이 없어서, contentTypeId별 기본값과
     * 장소명/카테고리명 키워드로 보수적으로 추정한다. 이 규칙은 is_indoor가 null인 행에만
     * 적용되므로, 다른 경로로 이미 채워진 값을 덮어쓰지 않는다.
     */
    private static WalkTags classifyWalkTags(int contentTypeId, String placeName, String categoryName) {
        String text = (nullToEmpty(placeName) + " " + nullToEmpty(categoryName));
        boolean heatSource = containsAny(text, "찜질방", "스파", "사우나", "온천", "한증막");
        boolean massageSpot = containsAny(text, "마사지", "안마", "맛사지");

        boolean indoor;
        int walkHard;
        switch (contentTypeId) {
            case 12 -> { // 관광지
                if (containsAny(text, "공원", "숲", "산", "하천", "둘레길", "생태", "광장", "정원")) {
                    indoor = false;
                    walkHard = 5;
                } else if (containsAny(text, "타워", "전망대", "박물관", "미술관", "전시관", "아쿠아리움")) {
                    indoor = true;
                    walkHard = 2;
                } else {
                    indoor = false;
                    walkHard = 4;
                }
            }
            case 14 -> { // 문화시설
                indoor = true;
                walkHard = containsAny(text, "영화관", "시네마") ? 1 : 2;
            }
            case 15 -> { // 축제공연행사
                if (containsAny(text, "공연장", "극장", "아트홀", "홀")) {
                    indoor = true;
                    walkHard = 1;
                } else {
                    indoor = false;
                    walkHard = 3;
                }
            }
            case 38 -> { // 쇼핑
                if (containsAny(text, "시장", "거리")) {
                    indoor = false;
                    walkHard = 3;
                } else {
                    indoor = true;
                    walkHard = 2;
                }
            }
            case 39 -> { // 음식점
                indoor = true;
                walkHard = 1;
            }
            default -> {
                indoor = false;
                walkHard = 3;
            }
        }
        return new WalkTags(indoor, heatSource, massageSpot, walkHard);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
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

    private record CategoryConfig(int contentTypeId, String label) {
    }

    private record WalkTags(boolean isIndoor, boolean isHeatSource, boolean isMassageSpot, int walkHard) {
    }

    public record CategoryResult(int contentTypeId, String label, int fetched, int saved, int skippedNoCoords) {
    }

    public record SyncResult(List<CategoryResult> categories, Instant syncedAt) {
    }
}
