package com.afterglow.scheduler;

import com.afterglow.domain.SyncRunLog;
import com.afterglow.repository.SyncRunLogRepository;
import io.sentry.Sentry;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 6개 스케줄러(병원/숙소/관광명소 동기화, 번역/상세정보 백필, Notion 동기화)가 공통으로 쓰는 실행 래퍼.
 * 실패 시 로그+Sentry로 보내는 것과, 시작/종료 시각·성공-실패를 {@code sync_run_log}에 남기는 것을
 * 한 곳에 모아뒀다 — 각 스케줄러가 개별 try/catch를 반복하지 않게.
 */
@Component
public class ScheduledJobRunner {

    private static final Logger log = LoggerFactory.getLogger(ScheduledJobRunner.class);
    private static final int ERROR_MESSAGE_MAX_LENGTH = 2000;

    private final SyncRunLogRepository syncRunLogRepository;
    private final DiscordNotifier discordNotifier;

    public ScheduledJobRunner(SyncRunLogRepository syncRunLogRepository, DiscordNotifier discordNotifier) {
        this.syncRunLogRepository = syncRunLogRepository;
        this.discordNotifier = discordNotifier;
    }

    public void run(String jobName, Runnable task) {
        Instant startedAt = Instant.now();
        try {
            task.run();
            syncRunLogRepository.save(SyncRunLog.success(jobName, startedAt, Instant.now()));
        } catch (Exception ex) {
            log.error("Scheduled job '{}' failed", jobName, ex);
            Sentry.captureException(ex);
            discordNotifier.notifyFailure(jobName, ex.getMessage());
            syncRunLogRepository.save(
                    SyncRunLog.failure(jobName, startedAt, Instant.now(), truncate(ex.getMessage())));
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > ERROR_MESSAGE_MAX_LENGTH
                ? message.substring(0, ERROR_MESSAGE_MAX_LENGTH)
                : message;
    }
}
