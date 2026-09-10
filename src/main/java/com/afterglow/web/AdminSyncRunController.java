package com.afterglow.web;

import com.afterglow.repository.SyncRunLogRepository;
import com.afterglow.web.dto.SyncRunLogResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 전용 — 배치 스케줄러(병원/숙소/관광명소 동기화, 번역/상세정보 백필, Notion 동기화) 실행 이력 조회. */
@RestController
@RequestMapping("/api/admin/sync-runs")
@Tag(name = "SyncRunLog", description = "관리자 전용 배치 스케줄러 실행 이력 조회")
public class AdminSyncRunController {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    private final SyncRunLogRepository syncRunLogRepository;

    public AdminSyncRunController(SyncRunLogRepository syncRunLogRepository) {
        this.syncRunLogRepository = syncRunLogRepository;
    }

    @Operation(
            summary = "배치 스케줄러 실행 이력 조회",
            description = "sync_run_log를 시작 시각 최신순으로 조회한다. limit 기본 50, 최대 200.")
    @GetMapping
    public List<SyncRunLogResponse> list(@RequestParam(defaultValue = "" + DEFAULT_LIMIT) int limit) {
        int boundedLimit = Math.min(Math.max(limit, 1), MAX_LIMIT);
        return syncRunLogRepository.findAllByOrderByStartedAtDesc(PageRequest.of(0, boundedLimit)).stream()
                .map(SyncRunLogResponse::from)
                .toList();
    }
}
