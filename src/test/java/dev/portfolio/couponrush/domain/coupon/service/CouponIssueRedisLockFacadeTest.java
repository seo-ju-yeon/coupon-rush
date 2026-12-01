package dev.portfolio.couponrush.domain.coupon.service;

import dev.portfolio.couponrush.common.exception.BusinessException;
import dev.portfolio.couponrush.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponIssueRedisLockFacadeTest {

    @Mock
    RedissonClient redissonClient;

    @Mock
    RLock lock;

    @Mock
    CouponIssueService couponIssueService;

    @InjectMocks
    CouponIssueRedisLockFacade facade;

    @BeforeEach
    void setUp() {
        when(redissonClient.getLock("coupon:issue:1")).thenReturn(lock);
    }

    @Test
    void issueCouponWithLockTimeoutFails() throws InterruptedException {
        when(lock.tryLock(10, TimeUnit.SECONDS)).thenReturn(false);

        BusinessException exception = assertThrows(
                BusinessException.class, () -> facade.issueCoupon(1L, 2L)
        );

        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COUPON_ISSUE_LOCK_TIMEOUT);
        verifyNoInteractions(couponIssueService);
        verify(lock, never()).unlock();
    }

    @Test
    void interruptedLockWaitRestoresInterruptFlag() throws InterruptedException {
        when(lock.tryLock(10, TimeUnit.SECONDS)).thenThrow(new InterruptedException());

        try {
            BusinessException exception = assertThrows(
                    BusinessException.class, () -> facade.issueCoupon(1L, 2L)
            );

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COUPON_ISSUE_LOCK_TIMEOUT);
            verifyNoInteractions(couponIssueService);
            verify(lock, never()).unlock();
        } finally {
            // 다음 테스트가 같은 스레드에서 실행될 수 있으므로 인터럽트 플래그를 정리함
            Thread.interrupted();
        }
    }
}
