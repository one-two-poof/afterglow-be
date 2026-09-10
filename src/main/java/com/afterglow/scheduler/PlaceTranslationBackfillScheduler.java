package com.afterglow.scheduler;

import com.afterglow.config.PlaceTranslationBackfillProperties;
import com.afterglow.service.PlaceTranslationBackfillService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 병원/숙소/관광명소 동기화(04:00/04:30/04:45)가 TourAPI·의료관광 API 공식 번역으로 채우지 못한
 * 자리를 {@link PlaceTranslationBackfillService}로 채운다.
 */
@Component
public class PlaceTranslationBackfillScheduler {

    private final PlaceTranslationBackfillProperties properties;
    private final PlaceTranslationBackfillService backfillService;
    private final ScheduledJobRunner jobRunner;

    public PlaceTranslationBackfillScheduler(
            PlaceTranslationBackfillProperties properties,
            PlaceTranslationBackfillService backfillService,
            ScheduledJobRunner jobRunner) {
        this.properties = properties;
        this.backfillService = backfillService;
        this.jobRunner = jobRunner;
    }

    @Scheduled(cron = "${place-translation.backfill.cron}")
    public void backfill() {
        if (!properties.enabled()) {
            return;
        }
        jobRunner.run("place-translation-backfill", backfillService::backfill);
    }
}
