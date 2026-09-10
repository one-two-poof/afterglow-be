package com.afterglow.web.dto;

import com.afterglow.domain.SyncRunLog;
import java.time.Instant;

public record SyncRunLogResponse(
        Long id,
        String jobName,
        Instant startedAt,
        Instant finishedAt,
        long durationMs,
        String status,
        String errorMessage) {

    public static SyncRunLogResponse from(SyncRunLog log) {
        return new SyncRunLogResponse(
                log.getId(),
                log.getJobName(),
                log.getStartedAt(),
                log.getFinishedAt(),
                log.durationMs(),
                log.getStatus().name(),
                log.getErrorMessage());
    }
}
