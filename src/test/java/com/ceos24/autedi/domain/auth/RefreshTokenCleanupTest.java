package com.ceos24.autedi.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ceos24.autedi.domain.academy.entity.Academy;
import com.ceos24.autedi.domain.academy.entity.SubscriptionStatus;
import com.ceos24.autedi.domain.academy.repository.AcademyRepository;
import com.ceos24.autedi.domain.auth.dto.request.TokenRefreshRequest;
import com.ceos24.autedi.domain.auth.dto.response.LoginResponse;
import com.ceos24.autedi.domain.auth.dto.response.TokenRefreshResponse;
import com.ceos24.autedi.domain.auth.entity.RefreshToken;
import com.ceos24.autedi.domain.auth.repository.RefreshTokenRepository;
import com.ceos24.autedi.domain.auth.scheduler.RefreshTokenCleanupProperties;
import com.ceos24.autedi.domain.auth.scheduler.RefreshTokenCleanupScheduler;
import com.ceos24.autedi.domain.auth.service.AuthService;
import com.ceos24.autedi.domain.auth.service.RefreshTokenCleanupService;
import com.ceos24.autedi.domain.user.entity.Role;
import com.ceos24.autedi.domain.user.entity.User;
import com.ceos24.autedi.domain.user.entity.UserStatus;
import com.ceos24.autedi.domain.user.repository.UserRepository;
import com.ceos24.autedi.global.exception.CustomException;
import com.ceos24.autedi.global.exception.ErrorCode;
import com.ceos24.autedi.global.util.TokenHashUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 배치별 실제 트랜잭션 커밋을 검증하기 위해 클래스 레벨 @Transactional 없이 실행하고 @AfterEach에서 정리한다. */
@SpringBootTest
class RefreshTokenCleanupTest {

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private RefreshTokenCleanupService cleanupService;

    @Autowired
    private RefreshTokenCleanupScheduler cleanupScheduler;

    @Autowired
    private RefreshTokenCleanupProperties properties;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Academy academy;
    private User user;

    @BeforeEach
    void setUp() {
        academy = academyRepository.save(Academy.builder()
                .name("토큰 정리 테스트 학원")
                .subscriptionStatus(SubscriptionStatus.ACTIVE)
                .planExpiresAt(LocalDateTime.now().plusMonths(3))
                .build());
        user = userRepository.save(User.builder()
                .academy(academy)
                .email("cleanup-" + UUID.randomUUID() + "@autedi.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .name("테스트교사")
                .role(Role.TEACHER)
                .status(UserStatus.ACTIVE)
                .build());
    }

    @AfterEach
    void tearDown() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
        academyRepository.deleteAll();
    }

    @Test
    @DisplayName("보존 기간이 지난 만료·폐기 토큰만 삭제하고, 유효 토큰과 보존 기간 내 만료·폐기 토큰은 유지한다")
    void deleteOnlyStaleTokens_preservesValidAndRecentRecords() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 15, 0, 0);
        LocalDateTime threshold = now.minusDays(7);

        // 유지 대상
        RefreshToken valid = saveToken(now.plusDays(14), null);
        RefreshToken expiredWithinRetention = saveToken(now.minusDays(3), null);
        RefreshToken expiredExactBoundary = saveToken(threshold, null);
        RefreshToken revokedRecent = saveToken(now.plusDays(14), now.minusHours(1));
        RefreshToken revokedExactBoundary = saveToken(now.plusDays(7), threshold);
        RefreshToken oldExpiredButRecentlyRevoked = saveToken(now.minusDays(30), now.minusDays(1));

        // 삭제 대상
        RefreshToken expiredStale = saveToken(threshold.minusSeconds(1), null);
        RefreshToken revokedStaleBeforeExpiry = saveToken(now.plusDays(6), threshold.minusSeconds(1));
        RefreshToken revokedStaleAfterExpiry = saveToken(now.minusDays(20), now.minusDays(10));

        int deleted = cleanupScheduler.runCleanup(now);

        assertThat(deleted).isEqualTo(3);

        // 유지 대상 모두 존재
        assertThat(refreshTokenRepository.findById(valid.getId())).isPresent();
        assertThat(refreshTokenRepository.findById(expiredWithinRetention.getId()))
                .isPresent();
        assertThat(refreshTokenRepository.findById(expiredExactBoundary.getId()))
                .isPresent();
        assertThat(refreshTokenRepository.findById(revokedRecent.getId())).isPresent();
        assertThat(refreshTokenRepository.findById(revokedExactBoundary.getId()))
                .isPresent();
        assertThat(refreshTokenRepository.findById(oldExpiredButRecentlyRevoked.getId()))
                .isPresent();

        // 삭제 대상 모두 제거
        assertThat(refreshTokenRepository.findById(expiredStale.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(revokedStaleBeforeExpiry.getId()))
                .isEmpty();
        assertThat(refreshTokenRepository.findById(revokedStaleAfterExpiry.getId()))
                .isEmpty();
    }

    @Test
    @DisplayName("실제 RTR 재발급 직후 정리를 실행해도 새 유효 토큰과 재사용 탐지용 최근 폐기 토큰이 모두 유지된다")
    void rtrReuseDetectionRecordIsPreservedAfterCleanup() {
        LoginResponse login = authService.issueTokens(user);
        TokenRefreshResponse rotated = authService.refresh(new TokenRefreshRequest(login.refreshToken()));

        // RTR 직후 정리 실행
        int deletedImmediately = cleanupScheduler.runCleanup(LocalDateTime.now());
        assertThat(deletedImmediately).isZero();

        String oldHash = TokenHashUtil.hashToken(login.refreshToken());
        String newHash = TokenHashUtil.hashToken(rotated.refreshToken());
        assertThat(refreshTokenRepository.findByTokenHash(oldHash)).isPresent();
        assertThat(refreshTokenRepository.findByTokenHash(newHash)).isPresent();

        // 폐기 기록이 남아 있으므로 이전 토큰 재사용 시 INVALID_TOKEN(미존재)이 아닌 EXPIRED_TOKEN으로 탐지된다
        assertThatThrownBy(() -> authService.refresh(new TokenRefreshRequest(login.refreshToken())))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.EXPIRED_TOKEN);

        // 보존 기간 경과 후(8일 뒤) 정리를 실행하면 이전 폐기 토큰만 삭제되고, 14일 수명의 새 토큰은 유지된다
        int deletedAfterRetention =
                cleanupScheduler.runCleanup(LocalDateTime.now().plusDays(8));
        assertThat(deletedAfterRetention).isEqualTo(1);
        assertThat(refreshTokenRepository.findByTokenHash(oldHash)).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash(newHash)).isPresent();
    }

    @Test
    @DisplayName("만료 보존 기간과 폐기 보존 기간을 다르게 설정하면 각 기준 시각을 독립적으로 적용한다")
    void separateRetentionPeriodsForExpiredAndRevokedTokens() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 15, 0, 0);
        RefreshTokenCleanupProperties customProps =
                new RefreshTokenCleanupProperties(3_600_000L, 60_000L, 7L, 14L, 500, 10);
        RefreshTokenCleanupScheduler customScheduler = new RefreshTokenCleanupScheduler(cleanupService, customProps);

        // 10일 전 폐기 & 9일 전 만료 -> 만료 보존(7일)은 지났지만 폐기 보존(14일) 이내이므로 유지되어야 함
        RefreshToken revokedWithin14Days = saveToken(now.minusDays(9), now.minusDays(10));
        // 15일 전 폐기 -> 삭제 대상
        RefreshToken revokedOver14Days = saveToken(now.minusDays(1), now.minusDays(15));
        // 8일 전 자연 만료(미폐기) -> 삭제 대상
        RefreshToken expiredOver7Days = saveToken(now.minusDays(8), null);

        int deleted = customScheduler.runCleanup(now);

        assertThat(deleted).isEqualTo(2);
        assertThat(refreshTokenRepository.findById(revokedWithin14Days.getId())).isPresent();
        assertThat(refreshTokenRepository.findById(revokedOver14Days.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(expiredOver7Days.getId())).isEmpty();
    }

    @Test
    @DisplayName("배치 삭제는 한 번 호출에 최대 batchSize건만 삭제하고 대상이 없으면 0을 반환한다")
    void deleteStaleTokensBatch_respectsBatchSize() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 15, 0, 0);
        LocalDateTime threshold = now.minusDays(7);

        for (int i = 0; i < 7; i++) {
            saveToken(threshold.minusHours(i + 1), null);
        }
        RefreshToken valid1 = saveToken(now.plusDays(10), null);
        RefreshToken valid2 = saveToken(now.plusDays(14), null);

        assertThat(cleanupService.deleteStaleTokensBatch(threshold, threshold, 3))
                .isEqualTo(3);
        assertThat(refreshTokenRepository.count()).isEqualTo(6);

        assertThat(cleanupService.deleteStaleTokensBatch(threshold, threshold, 3))
                .isEqualTo(3);
        assertThat(refreshTokenRepository.count()).isEqualTo(3);

        assertThat(cleanupService.deleteStaleTokensBatch(threshold, threshold, 3))
                .isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isEqualTo(2);

        // 삭제 대상이 없으면 예외 없이 0 반환
        assertThat(cleanupService.deleteStaleTokensBatch(threshold, threshold, 3))
                .isZero();
        assertThat(refreshTokenRepository.findById(valid1.getId())).isPresent();
        assertThat(refreshTokenRepository.findById(valid2.getId())).isPresent();
    }

    @Test
    @DisplayName("스케줄러 1회 실행은 batchSize * maxBatchesPerRun 상한까지만 삭제하고 잔여분은 다음 주기로 넘긴다")
    void schedulerRunCleanup_capsAtMaxBatchesPerRun() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 15, 0, 0);
        RefreshTokenCleanupProperties smallBatchProps =
                new RefreshTokenCleanupProperties(3_600_000L, 60_000L, 7L, 7L, 2, 3);
        RefreshTokenCleanupScheduler smallBatchScheduler =
                new RefreshTokenCleanupScheduler(cleanupService, smallBatchProps);

        List<Long> staleIds = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            staleIds.add(saveToken(now.minusDays(10), null).getId());
        }
        RefreshToken valid = saveToken(now.plusDays(14), null);

        // 1회 실행: batchSize(2) * maxBatchesPerRun(3) = 최대 6건 삭제
        int firstRun = smallBatchScheduler.runCleanup(now);
        assertThat(firstRun).isEqualTo(6);
        assertThat(refreshTokenRepository.count()).isEqualTo(2);

        // 2회 실행: 남은 1건 삭제
        int secondRun = smallBatchScheduler.runCleanup(now);
        assertThat(secondRun).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.findById(valid.getId())).isPresent();
        for (Long staleId : staleIds) {
            assertThat(refreshTokenRepository.findById(staleId)).isEmpty();
        }
    }

    @Test
    @DisplayName("설정값이 프로퍼티에 정상 바인딩되고 잘못된 값은 거부된다")
    void propertiesBindingAndValidation() {
        assertThat(properties.initialDelayMs()).isEqualTo(86_400_000L);
        assertThat(properties.expiredRetentionDays()).isEqualTo(7L);
        assertThat(properties.revokedRetentionDays()).isEqualTo(7L);
        assertThat(properties.batchSize()).isEqualTo(500);
        assertThat(properties.maxBatchesPerRun()).isEqualTo(10);

        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(0, 60000, 7, 7, 500, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(3600000, -1, 7, 7, 500, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(3600000, 60000, 0, 7, 500, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(3600000, 60000, 7, 0, 500, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(3600000, 60000, 7, 7, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupProperties(3600000, 60000, 7, 7, 500, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("스케줄러 실행 중 예외가 발생해도 스케줄러 스레드로 전파하지 않는다")
    void schedulerCleanup_swallowsUnexpectedRuntimeException() {
        RefreshTokenCleanupService failingService = new RefreshTokenCleanupService(refreshTokenRepository) {
            @Override
            public int deleteStaleTokensBatch(
                    LocalDateTime expiredThreshold, LocalDateTime revokedThreshold, int batchSize) {
                throw new IllegalStateException("simulated db error");
            }
        };
        RefreshTokenCleanupScheduler scheduler = new RefreshTokenCleanupScheduler(failingService, properties);

        assertThatCode(scheduler::cleanup).doesNotThrowAnyException();
    }

    private RefreshToken saveToken(LocalDateTime expiresAt, LocalDateTime revokedAt) {
        RefreshToken token = RefreshToken.builder()
                .user(user)
                .tokenHash(TokenHashUtil.hashToken(TokenHashUtil.generateRawToken()))
                .expiresAt(expiresAt)
                .build();
        if (revokedAt != null) {
            token.revoke(revokedAt);
        }
        return refreshTokenRepository.save(token);
    }
}
