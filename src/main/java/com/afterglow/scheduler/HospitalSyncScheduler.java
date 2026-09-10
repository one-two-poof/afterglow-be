package com.afterglow.scheduler;

import com.afterglow.config.HospitalSyncProperties;
import com.afterglow.service.HospitalSyncService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HospitalSyncScheduler {

    private final HospitalSyncProperties syncProperties;
    private final HospitalSyncService hospitalSyncService;
    private final ScheduledJobRunner jobRunner;

    public HospitalSyncScheduler(
            HospitalSyncProperties syncProperties,
            HospitalSyncService hospitalSyncService,
            ScheduledJobRunner jobRunner) {
        this.syncProperties = syncProperties;
        this.hospitalSyncService = hospitalSyncService;
        this.jobRunner = jobRunner;
    }

    @Scheduled(cron = "${hospital.sync.cron}")
    public void syncHospitals() {
        if (!syncProperties.enabled()) {
            return;
        }
        jobRunner.run("hospital-sync", hospitalSyncService::sync);
    }
}
