package com.afterglow.scheduler;

import com.afterglow.config.AccommodationSyncProperties;
import com.afterglow.config.TourApiProperties;
import com.afterglow.service.AccommodationSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AccommodationSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(AccommodationSyncScheduler.class);

    private final AccommodationSyncProperties syncProperties;
    private final TourApiProperties tourApiProperties;
    private final AccommodationSyncService accommodationSyncService;
    private final ScheduledJobRunner jobRunner;

    public AccommodationSyncScheduler(
            AccommodationSyncProperties syncProperties,
            TourApiProperties tourApiProperties,
            AccommodationSyncService accommodationSyncService,
            ScheduledJobRunner jobRunner) {
        this.syncProperties = syncProperties;
        this.tourApiProperties = tourApiProperties;
        this.accommodationSyncService = accommodationSyncService;
        this.jobRunner = jobRunner;
    }

    @Scheduled(cron = "${accommodation.sync.cron}")
    public void syncAccommodations() {
        if (!syncProperties.enabled()) {
            return;
        }
        if (!tourApiProperties.isConfigured()) {
            log.warn("Skipping accommodation sync: tourapi.service-key(DATA_GO_KR_SERVICE_KEY)가 설정되지 않았습니다.");
            return;
        }
        jobRunner.run("accommodation-sync", accommodationSyncService::sync);
    }
}
