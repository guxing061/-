package com.shopping.order;

import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import com.shopping.order.OrderDtos.AdminOrderSummary;
import com.shopping.order.OrderDtos.OrderDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
@Tag(name = "后台订单管理", description = "订单查询、详情和发货")
@SecurityRequirement(name = "bearerAuth")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @Operation(summary = "订单列表", description = "支持按状态、订单号和用户名筛选。")
    public ApiResponse<PageResponse<AdminOrderSummary>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String username,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", orderService.adminList(status, orderNo, username, page, size));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "订单详情")
    public ApiResponse<OrderDetail> detail(@PathVariable int orderId) {
        return ApiResponse.ok("获取成功", orderService.getAdminOrderDetail(orderId));
    }

    @PostMapping("/{orderId}/ship")
    @Operation(summary = "订单发货", description = "只有已支付订单可以发货。")
    public ApiResponse<OrderDetail> ship(@PathVariable int orderId) {
        return ApiResponse.ok("发货成功", orderService.shipOrder(orderId));
    }
}

