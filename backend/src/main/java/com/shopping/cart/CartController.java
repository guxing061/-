package com.shopping.cart;

import com.shopping.cart.CartDtos.AddCartRequest;
import com.shopping.cart.CartDtos.CartItemView;
import com.shopping.cart.CartDtos.UpdateCartRequest;
import com.shopping.common.api.ApiResponse;
import com.shopping.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
@Tag(name = "购物车", description = "当前用户购物车")
@SecurityRequirement(name = "bearerAuth")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "购物车列表")
    public ApiResponse<List<CartItemView>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("获取成功", cartService.list(user.userId()));
    }

    @PostMapping("/items")
    @Operation(summary = "加入购物车", description = "同一规格重复加入时数量累加。")
    public ApiResponse<List<CartItemView>> add(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AddCartRequest request
    ) {
        return ApiResponse.ok("已加入购物车", cartService.add(user.userId(), request));
    }

    @PutMapping("/items/{cartId}")
    @Operation(summary = "修改购物车数量")
    public ApiResponse<List<CartItemView>> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int cartId,
            @Valid @RequestBody UpdateCartRequest request
    ) {
        return ApiResponse.ok("数量已更新", cartService.update(user.userId(), cartId, request));
    }

    @DeleteMapping("/items/{cartId}")
    @Operation(summary = "移除购物车条目")
    public ApiResponse<List<CartItemView>> remove(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int cartId
    ) {
        return ApiResponse.ok("已移除", cartService.remove(user.userId(), cartId));
    }

    @DeleteMapping
    @Operation(summary = "清空购物车")
    public ApiResponse<List<CartItemView>> clear(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("购物车已清空", cartService.clear(user.userId()));
    }
}
