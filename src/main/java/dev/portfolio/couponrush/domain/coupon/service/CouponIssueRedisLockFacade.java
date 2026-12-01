package dev.portfolio.couponrush.domain.coupon.service;

import dev.portfolio.couponrush.common.exception.BusinessException;
import dev.portfolio.couponrush.common.exception.ErrorCode;
import dev.portfolio.couponrush.domain.coupon.dto.CouponIssueResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

@Log4j2
@Component
@RequiredArgsConstructor
public class CouponIssueRedisLockFacade {

    // 쿠폰별로 서로 다른 Redis 락을 만들기 위한 접두사
    private static final String LOCK_KEY_PREFIX = "coupon:issue:";

    // 락 획득을 기다릴 최대 시간
    private static final long LOCK_WAIT_TIME_SECONDS = 10;

    private final RedissonClient redissonClient;
    private final CouponIssueService couponIssueService;

    public CouponIssueResponse issueCoupon(
            Long couponId,
            Long userId
    ) {
        // 같은 쿠폰 ID를 사용하는 요청끼리 동일한 락을 공유함
        String lockKey = LOCK_KEY_PREFIX + couponId;
        RLock lock = acquireLock(lockKey);

        try {
            log.info(
                    "Redis 락 획득 성공: lockKey={}, userId={}",
                    lockKey, userId
            );

            /*
            별도의 Spring Bean인 CouponIssueService를 호출하므로
            Redis 락을 획득한 뒤 Service의 트랜잭션이 시작됨
             */
            return couponIssueService.issueCoupon(
                    couponId,
                    userId
            );
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();  // 락 해제

                log.info(
                        "Redis 락 해제 완료: lockKey={}, userId={}",
                        lockKey, userId
                );
            }
        }
    }

    private RLock acquireLock(String lockKey) {
        log.info("Redis 락 획득 시도: lockKey={}", lockKey);
        try {
            RLock lock = redissonClient.getLock(lockKey);
            // 임대 시간을 지정하지 않아 락을 보유하는 동안 Watchdog이 만료 시간을 갱신함
            if (!lock.tryLock(LOCK_WAIT_TIME_SECONDS, TimeUnit.SECONDS)) {
                throw new BusinessException(ErrorCode.COUPON_ISSUE_LOCK_TIMEOUT);
            }
            return lock;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.COUPON_ISSUE_LOCK_TIMEOUT);
        } catch (RedisException | CompletionException e) {
            // 다른 스레드의 Redis 초기 연결을 기다리면 연결 실패가 CompletionException에 담길 수 있음
            if (e instanceof CompletionException && !(e.getCause() instanceof RedisException)) {
                throw e;
            }
            log.warn("Redis 락 획득 실패: lockKey={}", lockKey, e);
            throw new BusinessException(ErrorCode.COUPON_ISSUE_LOCK_UNAVAILABLE);
        }
    }
}
