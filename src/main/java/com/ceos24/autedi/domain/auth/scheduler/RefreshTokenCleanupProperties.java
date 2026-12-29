package com.ceos24.autedi.domain.auth.scheduler;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 만료·폐기된 Refresh Token 정리 스케줄러 설정(app.auth.refresh-token-cleanup.*).
 *
 * <p>미폐기 만료 토큰과 폐기(RTR/로그아웃 등) 토큰의 보존 기간을 각각 지정할 수 있으며, 기본값은 모두 7일이다.
 */
@ConfigurationProperties(prefix = "app.auth.refresh-token-cleanup")
public record RefreshTokenCleanupProperties(
        @DefaultValue("3600000") long intervalMs,
        @DefaultValue("60000") long initialDelayMs,
        @DefaultValue("7") long expiredRetentionDays,
        @DefaultValue("7") long revokedRetentionDays,
        @DefaultValue("500") int batchSize,
        @DefaultValue("10") int maxBatchesPerRun) {

    public RefreshTokenCleanupProperties {
        if (intervalMs < 1) {
            throw new IllegalArgumentException("intervalMs는 1 이상이어야 합니다: " + intervalMs);
        }
        if (initialDelayMs < 0) {
            throw new IllegalArgumentException("initialDelayMs는 0 이상이어야 합니다: " + initialDelayMs);
        }
        if (expiredRetentionDays < 1) {
            throw new IllegalArgumentException("expiredRetentionDays는 1 이상이어야 합니다: " + expiredRetentionDays);
        }
        if (revokedRetentionDays < 1) {
            throw new IllegalArgumentException("revokedRetentionDays는 1 이상이어야 합니다: " + revokedRetentionDays);
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize는 1 이상이어야 합니다: " + batchSize);
        }
        if (maxBatchesPerRun < 1) {
            throw new IllegalArgumentException("maxBatchesPerRun은 1 이상이어야 합니다: " + maxBatchesPerRun);
        }
    }
}
