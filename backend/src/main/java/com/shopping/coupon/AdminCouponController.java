package com.shopping.coupon;

import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import com.shopping.coupon.CouponDtos.AdminCouponView;
import com.shopping.coupon.CouponDtos.CouponCreateRequest;
import com.shopping.coupon.CouponDtos.CouponUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/coupons")
@Tag(name = "后台优惠券管理", description = "优惠券模板维护和停止领取")
@SecurityRequirement(name = "bearerAuth")
public class AdminCouponController {

    private final CouponService couponService;

    public AdminCouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @GetMapping
    @Operation(summary = "优惠券模板列表")
    public ApiResponse<PageResponse<AdminCouponView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", couponService.adminList(keyword, page, size));
    }

    @PostMapping
    @Operation(summary = "新增优惠券模板")
    public ApiResponse<AdminCouponView> create(@Valid @RequestBody CouponCreateRequest request) {
        return ApiResponse.ok("优惠券已新增", couponService.create(request));
    }

    @PutMapping("/{couponId}")
    @Operation(summary = "编辑优惠券模板", description = "已有用户领取后只能改名称和领取状态。")
    public ApiResponse<AdminCouponView> update(
            @PathVariable int couponId,
            @Valid @RequestBody CouponUpdateRequest request
    ) {
        return ApiResponse.ok("优惠券已更新", couponService.update(couponId, request));
    }

    @DeleteMapping("/{couponId}")
    @Operation(summary = "删除优惠券模板")
    public ApiResponse<Void> delete(@PathVariable int couponId) {
        couponService.delete(couponId);
        return ApiResponse.ok("优惠券已删除", null);
    }
}
