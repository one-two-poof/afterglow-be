package com.afterglow.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.afterglow.domain.Attraction;
import com.afterglow.repository.AttractionRepository;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * 실제 small_business_attractions.csv(596행)/cultural_space_attractions.csv(709행, 그중
 * (place_name,address_name) 중복 2쌍)로 검증한다.
 */
@DataJpaTest
class AttractionCsvImportServiceTest {

    private static final Path SMALL_BUSINESS_CSV = Path.of("data/small_business_attractions.csv");
    private static final Path CULTURAL_SPACE_CSV = Path.of("data/cultural_space_attractions.csv");

    @Autowired
    private AttractionRepository repository;

    @Test
    void importsSmallBusinessAttractionsWithoutDuplicatesOnFirstRun() throws IOException {
        AttractionCsvImportService service = new AttractionCsvImportService(repository);

        AttractionCsvImportService.ImportResult result = service.importFrom(SMALL_BUSINESS_CSV);

        assertThat(result.skippedInvalid()).isZero();
        assertThat(result.skippedDuplicate()).isZero();
        assertThat(result.created()).isEqualTo(596);
        assertThat(repository.findBySource("SMALL_BUSINESS")).hasSize(596);
    }

    @Test
    void importsCulturalSpaceAttractionsAndReportsInSourceDuplicates() throws IOException {
        AttractionCsvImportService service = new AttractionCsvImportService(repository);

        AttractionCsvImportService.ImportResult result = service.importFrom(CULTURAL_SPACE_CSV);

        // 709행 중: "한국미술관" 1건은 map_y 값이 "37.5718961547884~2"처럼 깨져있어 파싱 실패(skippedInvalid),
        // (place_name,address_name) 완전일치 쌍이 2건 있어(자체 데이터 중복) 706건만 신규 생성된다.
        assertThat(result.skippedInvalid()).isEqualTo(1);
        assertThat(result.skippedDuplicate()).isEqualTo(2);
        assertThat(result.created()).isEqualTo(706);
        assertThat(repository.findBySource("SEOUL_CULTURAL_SPACE")).hasSize(706);
    }

    @Test
    void secondRunSkipsEverythingAsDuplicate() throws IOException {
        AttractionCsvImportService service = new AttractionCsvImportService(repository);
        service.importFrom(CULTURAL_SPACE_CSV);

        AttractionCsvImportService.ImportResult second = service.importFrom(CULTURAL_SPACE_CSV);

        assertThat(second.created()).isZero();
        assertThat(second.skippedInvalid()).isEqualTo(1);
        assertThat(second.skippedDuplicate()).isEqualTo(708);
        assertThat(repository.findBySource("SEOUL_CULTURAL_SPACE")).hasSize(706);
    }

    @Test
    void mapsFieldsCorrectlyForCulturalSpaceAttraction() throws IOException {
        AttractionCsvImportService service = new AttractionCsvImportService(repository);

        service.importFrom(CULTURAL_SPACE_CSV);

        Attraction ddp = repository.findByPlaceNameAndAddressName("DDP(동대문디자인플라자)", "서울특별시 중구 을지로 281")
                .orElseThrow();
        assertThat(ddp.getCategoryName()).isEqualTo("문화시설 > 기타");
        assertThat(ddp.getPrimaryTypeName()).isEqualTo("관광지");
        assertThat(ddp.getPhone()).isEqualTo("02-2153-0000");
        assertThat(ddp.getImageUrl()).contains("culture.seoul.go.kr");
        assertThat(ddp.getIsIndoor()).isTrue();
        assertThat(ddp.getIsHeatSource()).isFalse();
        assertThat(ddp.getWalkHard()).isEqualTo(3);
        assertThat(ddp.getSource()).isEqualTo("SEOUL_CULTURAL_SPACE");
        assertThat(ddp.getPlaceId()).isNull();
        assertThat(ddp.getTourismContentId()).isNull();
        assertThat(ddp.getPlaceUrl()).isNull();
    }
}
