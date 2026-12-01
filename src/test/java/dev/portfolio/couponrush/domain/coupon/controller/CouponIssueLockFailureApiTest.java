package dev.portfolio.couponrush.domain.coupon.controller;

import dev.portfolio.couponrush.common.config.SecurityConfig;
import dev.portfolio.couponrush.common.security.JwtAccessDeniedHandler;
import dev.portfolio.couponrush.common.security.JwtAuthenticationEntryPoint;
import dev.portfolio.couponrush.domain.coupon.service.CouponIssueRedisLockFacade;
import dev.portfolio.couponrush.domain.coupon.service.CouponIssueService;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisConnectionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CouponIssueController.class)
@Import({CouponIssueRedisLockFacade.class, SecurityConfig.class,
        JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class})
class CouponIssueLockFailureApiTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    RedissonClient redissonClient;

    @MockitoBean
    CouponIssueService couponIssueService;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @Test
    void redisConnectionFailureReturnsServiceUnavailable() throws Exception {
        when(redissonClient.getLock("coupon:issue:1"))
                .thenThrow(new RedisConnectionException("Redis connection failed"));

        mockMvc.perform(post("/api/coupons/1/issues")
                        .with(jwt().jwt(token -> token.subject("2"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("COUPON_ISSUE_LOCK_UNAVAILABLE"));

        verifyNoInteractions(couponIssueService);
    }
}
