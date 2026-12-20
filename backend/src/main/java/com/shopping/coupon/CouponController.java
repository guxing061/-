package com.shopping.coupon;

import com.shopping.common.api.ApiResponse;
import com.shopping.coupon.CouponDtos.ClaimResult;
import com.shopping.coupon.CouponDtos.CouponView;
import com.shopping.coupon.CouponDtos.MyCouponView;
import com.shopping.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/coupons")
@Tag(name = "优惠券", description = "领券中心、我的优惠券和领取")
@SecurityRequirement(name = "bearerAuth")
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @GetMapping("/available")
    @Operation(summary = "领券中心", description = "返回可领取或当前用户已领取且仍在有效期内的优惠券。")
    public ApiResponse<List<CouponView>> available(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("获取成功", couponService.availableForUser(user.userId()));
    }

    @GetMapping("/my")
    @Operation(summary = "我的优惠券", description = "status：0 未使用，1 已使用，2 已过期。按当前时间计算有效状态。")
    public ApiResponse<List<MyCouponView>> my(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("获取成功", couponService.myCoupons(user.userId()));
    }

    @PostMapping("/{couponId}/claim")
    @Operation(summary = "领取优惠券")
    public ApiResponse<ClaimResult> claim(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int couponId
    ) {
        return ApiResponse.ok("领取成功", couponService.claim(user.userId(), couponId));
    }
}

