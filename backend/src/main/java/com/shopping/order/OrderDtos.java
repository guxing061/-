package com.shopping.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemRequest(
            @NotNull(message = "规格编号不能为空") Integer skuId,
            @NotNull(message = "数量不能为空")
            @Min(value = 1, message = "购买数量必须大于 0") Integer quantity
    ) {
    }

    public record PlaceOrderRequest(
            @NotNull(message = "收货地址不能为空") Integer addressId,
            Integer ucId,
            @NotEmpty(message = "订单商品不能为空")
            @Valid
            List<OrderItemRequest> items
    ) {
    }

    public record OrderItemView(
            int itemId,
            int skuId,
            String productName,
            String spec,
            BigDecimal price,
            int quantity,
            BigDecimal subtotal,
            String imageUrl,
            boolean reviewed
    ) {
    }

    public record OrderSummary(
            int orderId,
            String orderNo,
            int status,
            String statusText,
            BigDecimal totalAmount,
            BigDecimal discount,
            BigDecimal payAmount,
            LocalDateTime createTime,
            LocalDateTime payTime,
            List<OrderItemView> items
    ) {
    }

    public record PaymentView(
            Integer payId,
            String payNo,
            Integer payMethod,
            BigDecimal amount,
            Integer status,
            LocalDateTime payTime
    ) {
    }

    public record OrderDetail(
            int orderId,
            String orderNo,
            int userId,
            String username,
            String receiverName,
            String receiverPhone,
            String receiverAddr,
            Integer ucId,
            String couponName,
            BigDecimal totalAmount,
            BigDecimal discount,
            BigDecimal payAmount,
            int status,
            String statusText,
            LocalDateTime createTime,
            LocalDateTime payTime,
            LocalDateTime shipTime,
            LocalDateTime completeTime,
            LocalDateTime cancelTime,
            LocalDateTime refundTime,
            List<OrderItemView> items,
            PaymentView payment
    ) {
    }

    public record AdminOrderSummary(
            int orderId,
            String orderNo,
            int userId,
            String username,
            int status,
            String statusText,
            BigDecimal payAmount,
            LocalDateTime createTime,
            LocalDateTime payTime,
            String receiverName
    ) {
    }

    public record PayRequest(
            @NotNull(message = "支付方式不能为空")
            @Min(value = 1, message = "支付方式不正确")
            @Max(value = 3, message = "支付方式不正确")
            Integer payMethod
    ) {
    }

    public record CreateReviewRequest(
            @NotNull(message = "规格编号不能为空") Integer skuId,
            @NotNull(message = "评分不能为空")
            @Min(value = 1, message = "评分必须在 1 到 5 星之间")
            @Max(value = 5, message = "评分必须在 1 到 5 星之间")
            Integer rating,
            @Size(max = 500, message = "评价内容不能超过 500 个字符")
            String content
    ) {
    }

    public record PlaceOrderResponse(
            int orderId,
            String orderNo,
            String message,
            BigDecimal payAmount,
            int status
    ) {
    }
}

