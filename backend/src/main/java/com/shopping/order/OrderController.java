package com.shopping.order;

import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import com.shopping.order.OrderDtos.CreateReviewRequest;
import com.shopping.order.OrderDtos.OrderDetail;
import com.shopping.order.OrderDtos.OrderSummary;
import com.shopping.order.OrderDtos.PayRequest;
import com.shopping.order.OrderDtos.PlaceOrderRequest;
import com.shopping.order.OrderDtos.PlaceOrderResponse;
import com.shopping.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "订单", description = "下单、支付、取消/退款、确认收货、评价和我的订单")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @Operation(summary = "我的订单", description = "可按订单状态筛选，分页返回。")
    public ApiResponse<PageResponse<OrderSummary>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", orderService.listUserOrders(user.userId(), status, page, size));
    }

    @PostMapping
    @Operation(summary = "提交订单", description = "结算选中商品；下单成功后对应购物车条目会被移除。")
    public ApiResponse<PlaceOrderResponse> place(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PlaceOrderRequest request
    ) {
        return ApiResponse.ok("下单成功", orderService.placeOrder(user.userId(), request));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "订单详情")
    public ApiResponse<OrderDetail> detail(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int orderId
    ) {
        return ApiResponse.ok("获取成功", orderService.getUserOrderDetail(user.userId(), orderId));
    }

    @PostMapping("/{orderId}/pay")
    @Operation(summary = "模拟支付", description = "支付方式：1 微信、2 支付宝、3 余额；均不接真实支付。")
    public ApiResponse<OrderDetail> pay(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int orderId,
            @Valid @RequestBody PayRequest request
    ) {
        return ApiResponse.ok("支付成功", orderService.payOrder(user.userId(), orderId, request.payMethod()));
    }

    @PostMapping("/{orderId}/cancel")
    @Operation(summary = "取消订单或退款", description = "待支付订单取消；已支付未发货订单直接模拟退款。")
    public ApiResponse<OrderDetail> cancel(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int orderId
    ) {
        return ApiResponse.ok("操作成功", orderService.cancelOrder(user.userId(), orderId));
    }

    @PostMapping("/{orderId}/confirm")
    @Operation(summary = "确认收货")
    public ApiResponse<OrderDetail> confirm(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int orderId
    ) {
        return ApiResponse.ok("确认收货成功", orderService.confirmOrder(user.userId(), orderId));
    }

    @PostMapping("/{orderId}/reviews")
    @Operation(summary = "评价已购商品", description = "每个已完成订单中的每种商品只能评价一次。")
    public ApiResponse<Integer> review(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int orderId,
            @Valid @RequestBody CreateReviewRequest request
    ) {
        return ApiResponse.ok("评价成功", orderService.createReview(user.userId(), orderId, request));
    }
}

