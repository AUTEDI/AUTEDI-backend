package com.ceos24.autedi.domain.auth.service;

import com.ceos24.autedi.domain.auth.repository.RefreshTokenRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 만료·폐기된 Refresh Token을 배치 단위로 삭제하는 서비스. */
@Service
@RequiredArgsConstructor
public class RefreshTokenCleanupService {

    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * 보존 기간이 지난 만료·폐기 Refresh Token을 최대 {@code batchSize}건 삭제한다.
     *
     * <p>단일 배치마다 별도 트랜잭션으로 커밋할 수 있도록 스케줄러에서 배치 단위로 호출한다. ID 목록을 먼저 조회한 뒤 PK 기준으로 삭제해 InnoDB 락
     * 범위를 최소화한다.
     */
    @Transactional
    public int deleteStaleTokensBatch(LocalDateTime expiredThreshold, LocalDateTime revokedThreshold, int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize는 1 이상이어야 합니다: " + batchSize);
        }
        List<Long> targetIds = refreshTokenRepository.findCleanupTargetIds(
                expiredThreshold, revokedThreshold, PageRequest.of(0, batchSize));
        if (targetIds.isEmpty()) {
            return 0;
        }
        return refreshTokenRepository.deleteByIdIn(targetIds);
    }
}
