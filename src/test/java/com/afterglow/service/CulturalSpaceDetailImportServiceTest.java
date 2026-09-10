package com.afterglow.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.afterglow.domain.Attraction;
import com.afterglow.domain.PlaceDetail;
import com.afterglow.domain.PlaceType;
import com.afterglow.repository.AttractionRepository;
import com.afterglow.repository.PlaceDetailRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * cultural_space_details.csv(709행)를 cultural_space_attractions.csv(709행, place_id 조인키)와
 * 함께 place_details에 반영하는 흐름을 검증한다. attractions CSV를 먼저 import해서 실제
 * attractions.id가 생성된 상태를 전제로 한다({@code CulturalSpaceDetailImportService} 클래스
 * 주석 참고 — place_id는 카카오 id가 아니라 이 두 CSV끼리만 통하는 조인키).
 *
 * <p>@DataJpaTest는 JPA 슬라이스만 띄워서 @Service 빈(PlaceDetailService)이 컨텍스트에 없다 —
 * ObjectMapper까지 직접 만들어 수동으로 생성한다.
 */
@DataJpaTest
class CulturalSpaceDetailImportServiceTest {

    private static final Path CULTURAL_SPACE_CSV = Path.of("data/cultural_space_attractions.csv");
    private static final Path DETAILS_CSV = Path.of("data/cultural_space_details.csv");

    @Autowired
    private AttractionRepository attractionRepository;

    @Autowired
    private PlaceDetailRepository placeDetailRepository;

    private PlaceDetailService placeDetailService;

    private PlaceDetailService placeDetailService() {
        if (placeDetailService == null) {
            placeDetailService = new PlaceDetailService(placeDetailRepository, new ObjectMapper());
        }
        return placeDetailService;
    }

    @Test
    void appliesDetailsAfterAttractionsAreImported() throws IOException {
        new AttractionCsvImportService(attractionRepository).importFrom(CULTURAL_SPACE_CSV);
        CulturalSpaceDetailImportService service =
                new CulturalSpaceDetailImportService(attractionRepository, placeDetailService());

        CulturalSpaceDetailImportService.ImportResult result = service.importFrom(CULTURAL_SPACE_CSV, DETAILS_CSV);

        // attractions import 기준(AttractionCsvImportServiceTest 참고): 709행 중 "한국미술관" 1건은
        // 좌표 파싱 실패로 attraction 자체가 없어 skippedNotFound, (place_name,address_name) 완전일치
        // 쌍 2건은 같은 attraction에 두 번 걸려 두 번째 처리분이 skippedAlreadyFilled로 빠진다.
        assertThat(result.skippedInvalid()).isZero();
        assertThat(result.skippedNotFound()).isEqualTo(1);
        assertThat(result.applied()).isEqualTo(706);
        assertThat(result.skippedAlreadyFilled()).isEqualTo(2);
        assertThat(placeDetailRepository.count()).isEqualTo(706);
    }

    @Test
    void secondRunSkipsAlreadyFilledDetails() throws IOException {
        new AttractionCsvImportService(attractionRepository).importFrom(CULTURAL_SPACE_CSV);
        CulturalSpaceDetailImportService service =
                new CulturalSpaceDetailImportService(attractionRepository, placeDetailService());
        service.importFrom(CULTURAL_SPACE_CSV, DETAILS_CSV);

        CulturalSpaceDetailImportService.ImportResult second = service.importFrom(CULTURAL_SPACE_CSV, DETAILS_CSV);

        assertThat(second.applied()).isZero();
        assertThat(second.skippedAlreadyFilled()).isEqualTo(708);
        assertThat(second.skippedNotFound()).isEqualTo(1);
        assertThat(placeDetailRepository.count()).isEqualTo(706);
    }

    @Test
    void mapsExtraInfoFieldsForDdp() throws IOException {
        new AttractionCsvImportService(attractionRepository).importFrom(CULTURAL_SPACE_CSV);
        CulturalSpaceDetailImportService service =
                new CulturalSpaceDetailImportService(attractionRepository, placeDetailService());
        service.importFrom(CULTURAL_SPACE_CSV, DETAILS_CSV);

        Attraction ddp = attractionRepository
                .findByPlaceNameAndAddressName("DDP(동대문디자인플라자)", "서울특별시 중구 을지로 281")
                .orElseThrow();
        PlaceDetail detail = placeDetailRepository
                .findByPlaceTypeAndPlaceId(PlaceType.ATTRACTION, ddp.getId())
                .orElseThrow();

        assertThat(detail.getOverview()).contains("DDP는 대한민국 서울특별시");
        assertThat(detail.getSource()).isEqualTo("SEOUL_CULTURAL_SPACE");
        assertThat(detail.getImages()).isNull();

        var extraInfo = placeDetailService().readExtraInfo(detail.getExtraInfo());
        assertThat(extraInfo.get("homepage")).isEqualTo("http://www.ddp.or.kr");
        assertThat(extraInfo.get("restDate")).contains("설날");
        assertThat(extraInfo).doesNotContainKey("useTime");
        assertThat(extraInfo).doesNotContainKey("useFee");
        assertThat(extraInfo).doesNotContainKey("seatCount");
        assertThat(extraInfo).doesNotContainKey("etc");
    }
}
