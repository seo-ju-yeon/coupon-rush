package dev.portfolio.couponrush.domain.coupon.service;

import dev.portfolio.couponrush.common.exception.BusinessException;
import dev.portfolio.couponrush.common.exception.ErrorCode;
import dev.portfolio.couponrush.domain.coupon.dto.CouponIssueResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisConnectionException;
import org.redisson.client.RedisTimeoutException;

import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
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

    @ParameterizedTest
    @MethodSource("redisFailures")
    void redisFailureDuringAcquisitionSkipsIssuance(RuntimeException failure) throws InterruptedException {
        when(lock.tryLock(10, TimeUnit.SECONDS)).thenThrow(failure);

        BusinessException exception = assertThrows(
                BusinessException.class, () -> facade.issueCoupon(1L, 2L)
        );

        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COUPON_ISSUE_LOCK_UNAVAILABLE);
        verifyNoInteractions(couponIssueService);
        verify(lock, never()).unlock();
    }

    static Stream<RuntimeException> redisFailures() {
        return Stream.of(
                new RedisConnectionException("Redis connection failed"),
                new RedisTimeoutException("Redis command timed out"),
                new CompletionException(new RedisConnectionException("Redis connection failed"))
        );
    }

    @Test
    void ownershipCheckFailurePreservesIssueResponse() throws InterruptedException {
        CouponIssueResponse response = mock(CouponIssueResponse.class);
        when(lock.tryLock(10, TimeUnit.SECONDS)).thenReturn(true);
        when(couponIssueService.issueCoupon(1L, 2L)).thenReturn(response);
        when(lock.isHeldByCurrentThread()).thenThrow(new RedisConnectionException("Redis disconnected"));

        assertThat(facade.issueCoupon(1L, 2L)).isSameAs(response);
        verify(lock, never()).unlock();
    }

    @Test
    void unlockFailurePreservesOriginalServiceException() throws InterruptedException {
        BusinessException soldOut = new BusinessException(ErrorCode.COUPON_SOLD_OUT);
        when(lock.tryLock(10, TimeUnit.SECONDS)).thenReturn(true);
        when(couponIssueService.issueCoupon(1L, 2L)).thenThrow(soldOut);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        doThrow(new IllegalMonitorStateException("Lock ownership lost")).when(lock).unlock();

        BusinessException exception = assertThrows(
                BusinessException.class, () -> facade.issueCoupon(1L, 2L)
        );

        assertThat(exception).isSameAs(soldOut);
        verify(lock).unlock();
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
