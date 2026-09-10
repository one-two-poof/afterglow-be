package com.afterglow.repository;

import com.afterglow.domain.SyncRunLog;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunLogRepository extends JpaRepository<SyncRunLog, Long> {

    List<SyncRunLog> findAllByOrderByStartedAtDesc(Pageable pageable);
}
