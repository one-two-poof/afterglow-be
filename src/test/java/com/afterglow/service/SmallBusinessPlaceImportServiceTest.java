package com.afterglow.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.afterglow.domain.PlaceType;
import com.afterglow.repository.HospitalAccommodationRepository;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * 실제 소상공인 CSV(data/small_business_accommodations_hospitals.csv, 11,028행)로
 * SmallBusinessPlaceImportService를 검증한다. 전체 Spring 컨텍스트(ShadeGraph 로딩 등) 없이
 * JPA 슬라이스만 띄우는 @DataJpaTest라 빠르다.
 */
@DataJpaTest
class SmallBusinessPlaceImportServiceTest {

    private static final Path CSV_PATH = Path.of("data/small_business_accommodations_hospitals.csv");

    @Autowired
    private HospitalAccommodationRepository repository;

    @Test
    void importsAllRowsWithoutDuplicatesOnFirstRun() throws IOException {
        SmallBusinessPlaceImportService service = new SmallBusinessPlaceImportService(repository);

        SmallBusinessPlaceImportService.ImportResult result = service.importFrom(CSV_PATH);

        assertThat(result.skippedInvalid()).isZero();
        assertThat(result.skippedDuplicate()).isZero();
        assertThat(result.created()).isEqualTo(11028);
        assertThat(repository.count()).isEqualTo(11028);
        assertThat(repository.findBySource("SMALL_BUSINESS")).hasSize(11028);
    }

    @Test
    void secondRunSkipsEverythingAsDuplicate() throws IOException {
        SmallBusinessPlaceImportService service = new SmallBusinessPlaceImportService(repository);
        service.importFrom(CSV_PATH);

        SmallBusinessPlaceImportService.ImportResult second = service.importFrom(CSV_PATH);

        assertThat(second.created()).isZero();
        assertThat(second.skippedDuplicate()).isEqualTo(11028);
        assertThat(repository.count()).isEqualTo(11028);
    }

    @Test
    void mapsPlaceTypeAndPrimaryTypeNameCorrectly() throws IOException {
        SmallBusinessPlaceImportService service = new SmallBusinessPlaceImportService(repository);

        service.importFrom(CSV_PATH);

        var accommodation = repository
                .search(PlaceType.ACCOMMODATION, "소피텔앰배서더서울호텔앤서비스드레지던스", null, null, null, null)
                .stream()
                .findFirst()
                .orElseThrow();
        assertThat(accommodation.getPrimaryTypeName()).isEqualTo("숙소");
        assertThat(accommodation.getCategoryName()).isEqualTo("숙박 > 일반 숙박 > 여관/모텔");
        assertThat(accommodation.getAddressName()).isEqualTo("서울특별시 송파구 신천동 29-1");
        assertThat(accommodation.getSource()).isEqualTo("SMALL_BUSINESS");
        assertThat(accommodation.getPlaceId()).isNull();
        assertThat(accommodation.getTourismContentId()).isNull();
    }
}
