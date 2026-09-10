package com.afterglow.scheduler;

import com.afterglow.config.SyncProperties;
import com.afterglow.service.NotionSyncService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotionSyncScheduler {

    private final SyncProperties syncProperties;
    private final NotionSyncService notionSyncService;
    private final ScheduledJobRunner jobRunner;

    public NotionSyncScheduler(
            SyncProperties syncProperties, NotionSyncService notionSyncService, ScheduledJobRunner jobRunner) {
        this.syncProperties = syncProperties;
        this.notionSyncService = notionSyncService;
        this.jobRunner = jobRunner;
    }

    @Scheduled(cron = "${sync.cron}")
    public void syncNotionDatabase() {
        if (!syncProperties.enabled()) {
            return;
        }
        jobRunner.run("notion-sync", notionSyncService::syncFromNotion);
    }
}
