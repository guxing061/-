package com.shopping.cart;

import com.shopping.cart.CartDtos.AddCartRequest;
import com.shopping.cart.CartDtos.CartItemView;
import com.shopping.cart.CartDtos.UpdateCartRequest;
import com.shopping.common.exception.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class CartService {

    private final JdbcClient jdbcClient;

    public CartService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<CartItemView> list(int userId) {
        return queryCart(userId);
    }

    @Transactional
    public List<CartItemView> add(int userId, AddCartRequest request) {
        SkuState sku = lockSku(request.skuId());
        if (sku.productStatus() != 1) {
            throw ApiException.badRequest("商品已下架");
        }
        if (request.quantity() > sku.stock()) {
            throw ApiException.conflict("库存不足");
        }

        Optional<CartRow> existing = jdbcClient.sql("""
                        SELECT cart_id, quantity FROM cart_item
                        WHERE user_id = :userId AND sku_id = :skuId
                        """)
                .param("userId", userId)
                .param("skuId", request.skuId())
                .query((rs, rowNum) -> new CartRow(rs.getInt("cart_id"), rs.getInt("quantity")))
                .optional();
        if (existing.isPresent()) {
            long newQuantity = (long) existing.get().quantity() + request.quantity();
            if (newQuantity > sku.stock()) {
                throw ApiException.conflict("库存不足，购物车数量不能超过库存");
            }
            jdbcClient.sql("UPDATE cart_item SET quantity = :quantity WHERE cart_id = :cartId")
                    .param("quantity", newQuantity)
                    .param("cartId", existing.get().cartId())
                    .update();
        } else {
            jdbcClient.sql("""
                            INSERT INTO cart_item (user_id, sku_id, quantity)
                            VALUES (:userId, :skuId, :quantity)
                            """)
                    .param("userId", userId)
                    .param("skuId", request.skuId())
                    .param("quantity", request.quantity())
                    .update();
        }
        return queryCart(userId);
    }

    @Transactional
    public List<CartItemView> update(int userId, int cartId, UpdateCartRequest request) {
        Optional<Integer> ownedSku = findOwnedSku(userId, cartId);
        if (ownedSku.isEmpty()) {
            throw ApiException.notFound("购物车条目不存在");
        }
        SkuState sku = lockSku(ownedSku.get());
        if (sku.productStatus() != 1) {
            throw ApiException.badRequest("商品已下架");
        }
        if (request.quantity() > sku.stock()) {
            throw ApiException.conflict("库存不足");
        }
        jdbcClient.sql("UPDATE cart_item SET quantity = :quantity WHERE cart_id = :cartId AND user_id = :userId")
                .param("quantity", request.quantity())
                .param("cartId", cartId)
                .param("userId", userId)
                .update();
        return queryCart(userId);
    }

    @Transactional
    public List<CartItemView> remove(int userId, int cartId) {
        int updated = jdbcClient.sql("DELETE FROM cart_item WHERE cart_id = :cartId AND user_id = :userId")
                .param("cartId", cartId)
                .param("userId", userId)
                .update();
        if (updated == 0) {
            throw ApiException.notFound("购物车条目不存在");
        }
        return queryCart(userId);
    }

    @Transactional
    public List<CartItemView> clear(int userId) {
        jdbcClient.sql("DELETE FROM cart_item WHERE user_id = :userId")
                .param("userId", userId)
                .update();
        return List.of();
    }

    @Transactional
    public void removeOrderedSkus(int userId, List<Integer> skuIds) {
        for (Integer skuId : skuIds) {
            jdbcClient.sql("DELETE FROM cart_item WHERE user_id = :userId AND sku_id = :skuId")
                    .param("userId", userId)
                    .param("skuId", skuId)
                    .update();
        }
    }

    private List<CartItemView> queryCart(int userId) {
        return jdbcClient.sql("""
                        SELECT ci.cart_id, ci.sku_id, ci.quantity,
                               s.product_id, s.spec, s.price, s.stock,
                               p.product_name, p.status AS product_status,
                               (SELECT pi.image_url FROM product_image pi
                                WHERE pi.product_id = p.product_id
                                ORDER BY pi.is_primary DESC, pi.sort_order ASC, pi.image_id ASC LIMIT 1) AS image_url
                        FROM cart_item ci
                        JOIN sku s ON s.sku_id = ci.sku_id
                        JOIN product p ON p.product_id = s.product_id
                        WHERE ci.user_id = :userId
                        ORDER BY ci.cart_id DESC
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> {
                    int quantity = rs.getInt("quantity");
                    int stock = rs.getInt("stock");
                    BigDecimal price = rs.getBigDecimal("price");
                    boolean available = rs.getInt("product_status") == 1 && stock >= quantity;
                    return new CartItemView(
                            rs.getInt("cart_id"),
                            rs.getInt("sku_id"),
                            rs.getInt("product_id"),
                            rs.getString("product_name"),
                            rs.getString("spec"),
                            price,
                            stock,
                            quantity,
                            available,
                            rs.getString("image_url"),
                            price.multiply(BigDecimal.valueOf(quantity))
                    );
                })
                .list();
    }

    private Optional<Integer> findOwnedSku(int userId, int cartId) {
        return jdbcClient.sql("SELECT sku_id FROM cart_item WHERE cart_id = :cartId AND user_id = :userId")
                .param("cartId", cartId)
                .param("userId", userId)
                .query(Integer.class)
                .optional();
    }

    private SkuState lockSku(int skuId) {
        return jdbcClient.sql("""
                        SELECT s.stock, p.status AS product_status
                        FROM sku s
                        JOIN product p ON p.product_id = s.product_id
                        WHERE s.sku_id = :skuId
                        FOR UPDATE
                        """)
                .param("skuId", skuId)
                .query((rs, rowNum) -> new SkuState(rs.getInt("stock"), rs.getInt("product_status")))
                .optional()
                .orElseThrow(() -> ApiException.badRequest("商品规格不存在"));
    }

    private record SkuState(int stock, int productStatus) {
    }

    private record CartRow(int cartId, int quantity) {
    }
}

