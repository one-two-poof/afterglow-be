package com.afterglow.scheduler;

import com.afterglow.config.HospitalSyncProperties;
import com.afterglow.service.HospitalSyncService;
import io.sentry.Sentry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HospitalSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(HospitalSyncScheduler.class);

    private final HospitalSyncProperties syncProperties;
    private final HospitalSyncService hospitalSyncService;

    public HospitalSyncScheduler(
            HospitalSyncProperties syncProperties,
            HospitalSyncService hospitalSyncService) {
        this.syncProperties = syncProperties;
        this.hospitalSyncService = hospitalSyncService;
    }

    @Scheduled(cron = "${hospital.sync.cron}")
    public void syncHospitals() {
        if (!syncProperties.enabled()) {
            return;
        }
        try {
            hospitalSyncService.sync();
        } catch (Exception ex) {
            log.error("Scheduled hospital sync failed", ex);
            Sentry.captureException(ex);
        }
    }
}
