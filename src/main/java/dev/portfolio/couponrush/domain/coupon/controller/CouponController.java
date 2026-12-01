package dev.portfolio.couponrush.domain.coupon.controller;

import dev.portfolio.couponrush.common.exception.BusinessException;
import dev.portfolio.couponrush.common.exception.ErrorCode;
import dev.portfolio.couponrush.domain.coupon.dto.CouponCreateRequest;
import dev.portfolio.couponrush.domain.coupon.dto.CouponResponse;
import dev.portfolio.couponrush.domain.coupon.service.CouponService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(
        name = "쿠폰 API",
        description = "쿠폰 생성, 오픈 및 조회 기능을 제공함"
)
@Log4j2
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/coupons")
public class CouponController {

    private final CouponService couponService;

    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "쿠폰 생성",
            description = "쿠폰 정보와 발급 수량 및 기간을 입력받아 새로운 쿠폰을 생성함"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "쿠폰 생성 성공"),
            @ApiResponse(responseCode = "400", description = "요청값 또는 쿠폰 기간 검증 실패")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CouponResponse createCoupon(@Valid @RequestBody CouponCreateRequest request) {
        log.info("쿠폰 생성 요청: name={}", request.getName());

        return couponService.createCoupon(request);
    }

    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "쿠폰 오픈",
            description = "관리자가 대기 상태인 쿠폰을 발급할 수 있도록 오픈함"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "쿠폰 오픈 성공"),
            @ApiResponse(responseCode = "401", description = "인증 필요"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 필요"),
            @ApiResponse(responseCode = "404", description = "쿠폰을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "오픈할 수 없는 상태이거나 동시 변경 충돌")
    })
    @PostMapping("/{couponId}/open")
    public CouponResponse openCoupon(@PathVariable Long couponId) {
        try {
            return couponService.openCoupon(couponId);
        } catch (OptimisticLockingFailureException e) {
            log.info("쿠폰 오픈 중 동시 변경 충돌: couponId={}", couponId, e);
            throw new BusinessException(ErrorCode.COUPON_OPEN_CONFLICT);
        }
    }

    @Operation(
            summary = "쿠폰 단건 조회",
            description = "쿠폰 ID로 쿠폰 정보를 조회함"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "쿠폰 조회 성공"),
            @ApiResponse(responseCode = "404", description = "쿠폰을 찾을 수 없음")
    })
    @GetMapping("/{couponId}")
    public CouponResponse getCoupon(
            @Parameter(description = "조회할 쿠폰 ID", example = "1")
            @PathVariable Long couponId) {
        log.info("쿠폰 단건 조회 요청: couponId={}", couponId);

        return couponService.getCoupon(couponId);
    }

    @Operation(
            summary = "쿠폰 목록 조회",
            description = "등록된 전체 쿠폰 목록을 조회함"
    )
    @ApiResponse(responseCode = "200", description = "쿠폰 목록 조회 성공")
    @GetMapping
    public List<CouponResponse> getCoupons() {
        log.info("쿠폰 목록 조회 요청");

        return couponService.getCoupons();
    }
}
