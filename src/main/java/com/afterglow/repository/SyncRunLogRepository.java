package com.afterglow.repository;

import com.afterglow.domain.SyncRunLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunLogRepository extends JpaRepository<SyncRunLog, Long> {
}
