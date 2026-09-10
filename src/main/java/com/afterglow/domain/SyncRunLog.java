package com.afterglow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * 스케줄러(병원/숙소/관광명소 동기화, 번역/상세정보 백필, Notion 동기화) 1회 실행 기록.
 * {@link com.afterglow.scheduler.ScheduledJobRunner}가 실행이 끝날 때마다 한 행씩 남긴다.
 */
@Entity
@Table(name = "sync_run_log")
public class SyncRunLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false, length = 64)
    private String jobName;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SyncRunStatus status;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    protected SyncRunLog() {
    }

    private SyncRunLog(
            String jobName, Instant startedAt, Instant finishedAt, SyncRunStatus status, String errorMessage) {
        this.jobName = jobName;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.status = status;
        this.errorMessage = errorMessage;
    }

    public static SyncRunLog success(String jobName, Instant startedAt, Instant finishedAt) {
        return new SyncRunLog(jobName, startedAt, finishedAt, SyncRunStatus.SUCCESS, null);
    }

    public static SyncRunLog failure(String jobName, Instant startedAt, Instant finishedAt, String errorMessage) {
        return new SyncRunLog(jobName, startedAt, finishedAt, SyncRunStatus.FAILURE, errorMessage);
    }

    public long durationMs() {
        return finishedAt.toEpochMilli() - startedAt.toEpochMilli();
    }

    public Long getId() { return id; }
    public String getJobName() { return jobName; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public SyncRunStatus getStatus() { return status; }
    public String getErrorMessage() { return errorMessage; }
}
