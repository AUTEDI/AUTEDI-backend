package com.ceos24.autedi.domain.auth.repository;

import com.ceos24.autedi.domain.auth.entity.RefreshToken;
import com.ceos24.autedi.domain.user.entity.User;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @EntityGraph(attributePaths = {"user", "user.academy"})
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :now WHERE r.user = :user AND r.revokedAt IS NULL")
    void revokeAllByUser(@Param("user") User user, @Param("now") LocalDateTime now);

    /**
     * 정리 대상 Refresh Token ID를 배치 크기만큼 조회한다.
     *
     * <p>미폐기 토큰은 만료 시각(expiresAt), 폐기 토큰은 폐기 시각(revokedAt) 기준으로 보존 기간이 지난 행만 선별해 유효 토큰과 최근 RTR 폐기 기록을
     * 보호한다.
     */
    @Query("SELECT r.id FROM RefreshToken r "
            + "WHERE (r.revokedAt IS NULL AND r.expiresAt < :expiredThreshold) "
            + "OR (r.revokedAt IS NOT NULL AND r.revokedAt < :revokedThreshold) "
            + "ORDER BY r.id ASC")
    List<Long> findCleanupTargetIds(
            @Param("expiredThreshold") LocalDateTime expiredThreshold,
            @Param("revokedThreshold") LocalDateTime revokedThreshold,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM RefreshToken r WHERE r.id IN :ids")
    int deleteByIdIn(@Param("ids") Collection<Long> ids);
}
