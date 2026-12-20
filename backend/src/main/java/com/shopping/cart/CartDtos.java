package com.shopping.cart;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public final class CartDtos {

    private CartDtos() {
    }

    public record CartItemView(
            int cartId,
            int skuId,
            int productId,
            String productName,
            String spec,
            BigDecimal price,
            int stock,
            int quantity,
            boolean available,
            String imageUrl,
            BigDecimal subtotal
    ) {
    }

    public record AddCartRequest(
            @NotNull(message = "规格编号不能为空") Integer skuId,
            @NotNull(message = "数量不能为空") @Min(value = 1, message = "数量必须大于 0") Integer quantity
    ) {
    }

    public record UpdateCartRequest(
            @NotNull(message = "数量不能为空") @Min(value = 1, message = "数量必须大于 0") Integer quantity
    ) {
    }
}

