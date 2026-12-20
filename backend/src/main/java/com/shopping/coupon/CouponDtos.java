package com.shopping.coupon;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class CouponDtos {

    private CouponDtos() {
    }

    public record CouponView(
            int couponId,
            String couponName,
            BigDecimal threshold,
            BigDecimal amount,
            int totalCount,
            int remainCount,
            int status,
            LocalDateTime startTime,
            LocalDateTime endTime,
            boolean claimed
    ) {
    }

    public record AdminCouponView(
            int couponId,
            String couponName,
            BigDecimal threshold,
            BigDecimal amount,
            int totalCount,
            int remainCount,
            int status,
            LocalDateTime startTime,
            LocalDateTime endTime,
            int claimedCount
    ) {
    }

    public record MyCouponView(
            int ucId,
            int couponId,
            String couponName,
            BigDecimal threshold,
            BigDecimal amount,
            int status,
            LocalDateTime startTime,
            LocalDateTime endTime,
            LocalDateTime getTime
    ) {
    }

    public record ClaimResult(Integer ucId, String message) {
    }

    public record CouponCreateRequest(
            @NotBlank(message = "优惠券名称不能为空")
            @Size(max = 100, message = "优惠券名称不能超过 100 个字符")
            String couponName,

            @NotNull(message = "使用门槛不能为空")
            @DecimalMin(value = "0.01", message = "使用门槛必须大于 0")
            BigDecimal threshold,

            @NotNull(message = "抵扣金额不能为空")
            @DecimalMin(value = "0.01", message = "抵扣金额必须大于 0")
            BigDecimal amount,

            @NotNull(message = "发放总量不能为空")
            @Min(value = 1, message = "发放总量必须大于 0")
            Integer totalCount,

            @NotNull(message = "生效时间不能为空") LocalDateTime startTime,
            @NotNull(message = "失效时间不能为空") LocalDateTime endTime,

            @Min(value = 0, message = "领取状态不正确")
            Integer status
    ) {
    }

    public record CouponUpdateRequest(
            @NotBlank(message = "优惠券名称不能为空")
            @Size(max = 100, message = "优惠券名称不能超过 100 个字符")
            String couponName,

            @NotNull(message = "使用门槛不能为空")
            @DecimalMin(value = "0.01", message = "使用门槛必须大于 0")
            BigDecimal threshold,

            @NotNull(message = "抵扣金额不能为空")
            @DecimalMin(value = "0.01", message = "抵扣金额必须大于 0")
            BigDecimal amount,

            @NotNull(message = "发放总量不能为空")
            @Min(value = 1, message = "发放总量必须大于 0")
            Integer totalCount,

            @NotNull(message = "生效时间不能为空") LocalDateTime startTime,
            @NotNull(message = "失效时间不能为空") LocalDateTime endTime,

            @Min(value = 0, message = "领取状态不正确")
            Integer status
    ) {
    }
}
