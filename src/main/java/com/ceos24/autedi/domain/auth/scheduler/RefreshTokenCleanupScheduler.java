package com.ceos24.autedi.domain.auth.scheduler;

import com.ceos24.autedi.domain.auth.service.RefreshTokenCleanupService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 만료·폐기된 Refresh Token을 주기적으로 정리하는 스케줄러.
 *
 * <p>저사양 DB 부하와 공용 스케줄러 스레드 점유를 줄이기 위해 배치 크기(batchSize)와 1회 실행당 최대 배치 수(maxBatchesPerRun)를 제한하고,
 * 각 배치를 별도 트랜잭션으로 커밋한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupScheduler {

    private final RefreshTokenCleanupService refreshTokenCleanupService;
    private final RefreshTokenCleanupProperties properties;

    @Scheduled(
            fixedDelayString = "${app.auth.refresh-token-cleanup.interval-ms:3600000}",
            initialDelayString = "${app.auth.refresh-token-cleanup.initial-delay-ms:60000}")
    public void cleanup() {
        try {
            runCleanup(LocalDateTime.now());
        } catch (RuntimeException e) {
            log.error("[auth] 만료·폐기 리프레시 토큰 삭제 실패: errorType={}", e.getClass().getSimpleName(), e);
        }
    }

    /** 기준 시각을 받아 최대 {@code maxBatchesPerRun}회까지 배치 삭제를 수행하고 총 삭제 건수를 반환한다. */
    public int runCleanup(LocalDateTime now) {
        long startNanos = System.nanoTime();
        LocalDateTime expiredThreshold = now.minusDays(properties.expiredRetentionDays());
        LocalDateTime revokedThreshold = now.minusDays(properties.revokedRetentionDays());
        int batchSize = properties.batchSize();
        int maxBatches = properties.maxBatchesPerRun();

        int totalDeleted = 0;
        int batches = 0;
        boolean hasMore = false;

        for (int i = 0; i < maxBatches; i++) {
            int deleted =
                    refreshTokenCleanupService.deleteStaleTokensBatch(expiredThreshold, revokedThreshold, batchSize);
            if (deleted == 0) {
                break;
            }
            totalDeleted += deleted;
            batches++;
            if (deleted < batchSize) {
                break;
            }
            if (i == maxBatches - 1) {
                hasMore = true;
            }
        }

        if (totalDeleted > 0) {
            long totalMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.info(
                    "[auth] 만료·폐기 리프레시 토큰 삭제: deletedCount={}, batches={}, hasMore={}, totalMs={}",
                    totalDeleted,
                    batches,
                    hasMore,
                    totalMs);
        }
        return totalDeleted;
    }
}
