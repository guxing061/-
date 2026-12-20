package com.shopping.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping.address.AddressService;
import com.shopping.cart.CartService;
import com.shopping.common.api.PageResponse;
import com.shopping.common.exception.ApiException;
import com.shopping.order.OrderDtos.AdminOrderSummary;
import com.shopping.order.OrderDtos.CreateReviewRequest;
import com.shopping.order.OrderDtos.OrderDetail;
import com.shopping.order.OrderDtos.OrderItemRequest;
import com.shopping.order.OrderDtos.OrderItemView;
import com.shopping.order.OrderDtos.OrderSummary;
import com.shopping.order.OrderDtos.PaymentView;
import com.shopping.order.OrderDtos.PlaceOrderRequest;
import com.shopping.order.OrderDtos.PlaceOrderResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final JdbcClient jdbcClient;
    private final OrderProcedureGateway orderProcedureGateway;
    private final AddressService addressService;
    private final CartService cartService;
    private final ObjectMapper objectMapper;
    private final int paymentTimeoutMinutes;

    public OrderService(
            JdbcClient jdbcClient,
            OrderProcedureGateway orderProcedureGateway,
            AddressService addressService,
            CartService cartService,
            ObjectMapper objectMapper,
            @Value("${app.order.payment-timeout-minutes:30}") int paymentTimeoutMinutes
    ) {
        this.jdbcClient = jdbcClient;
        this.orderProcedureGateway = orderProcedureGateway;
        this.addressService = addressService;
        this.cartService = cartService;
        this.objectMapper = objectMapper;
        this.paymentTimeoutMinutes = paymentTimeoutMinutes;
    }

    public PlaceOrderResponse placeOrder(int userId, PlaceOrderRequest request) {
        if (request.items() == null || request.items().isEmpty()) {
            throw ApiException.badRequest("请选择要购买的商品");
        }
        if (addressService.findOwned(userId, request.addressId()).isEmpty()) {
            throw ApiException.badRequest("收货地址不存在");
        }
        int ucId = request.ucId() == null ? 0 : request.ucId();
        if (ucId < 0) {
            throw ApiException.badRequest("优惠券编号不正确");
        }

        String itemsJson;
        try {
            List<Map<String, Object>> procedureItems = request.items().stream()
                    .map(item -> Map.<String, Object>of(
                            "sku_id", item.skuId(),
                            "quantity", item.quantity()
                    ))
                    .collect(Collectors.toList());
            itemsJson = objectMapper.writeValueAsString(procedureItems);
        } catch (JsonProcessingException exception) {
            throw ApiException.badRequest("订单商品格式不正确");
        }

        OrderProcedureGateway.PlaceResult result =
                orderProcedureGateway.placeOrder(userId, request.addressId(), itemsJson, ucId);
        if (result.orderNo() == null) {
            throw orderFailure(result.message());
        }
        Integer orderId = jdbcClient.sql("SELECT order_id FROM orders WHERE order_no = :orderNo")
                .param("orderNo", result.orderNo())
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> ApiException.internal("下单后无法读取订单"));
        List<Integer> skuIds = request.items().stream()
                .map(OrderItemRequest::skuId)
                .distinct()
                .collect(Collectors.toList());
        cartService.removeOrderedSkus(userId, skuIds);
        BigDecimal payAmount = jdbcClient.sql("SELECT pay_amount FROM orders WHERE order_id = :orderId")
                .param("orderId", orderId)
                .query(BigDecimal.class)
                .single();
        return new PlaceOrderResponse(orderId, result.orderNo(), result.message(), payAmount, 1);
    }

    public PageResponse<OrderSummary> listUserOrders(int userId, Integer status, int page, int size) {
        validateStatusFilter(status);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Map<String, Object> params = new HashMap<>();
        params.put("userId", userId);
        StringBuilder where = new StringBuilder(" WHERE o.user_id = :userId");
        if (status != null) {
            where.append(" AND o.status = :status");
            params.put("status", status);
        }
        Integer total = jdbcClient.sql("SELECT COUNT(*) FROM orders o" + where)
                .params(params)
                .query(Integer.class)
                .single();
        List<OrderHead> heads = jdbcClient.sql("""
                        SELECT o.order_id, o.order_no, o.status, o.total_amount, o.discount,
                               o.pay_amount, o.create_time, o.pay_time
                        FROM orders o
                        """ + where + " ORDER BY o.create_time DESC, o.order_id DESC LIMIT "
                        + ((safePage - 1) * safeSize) + ", " + safeSize)
                .params(params)
                .query(OrderService::mapOrderHead)
                .list();
        List<OrderSummary> content = heads.stream()
                .map(head -> new OrderSummary(
                        head.orderId(),
                        head.orderNo(),
                        head.status(),
                        statusText(head.status()),
                        head.totalAmount(),
                        head.discount(),
                        head.payAmount(),
                        head.createTime(),
                        head.payTime(),
                        findOrderItems(head.orderId())
                ))
                .toList();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }

    public OrderDetail getUserOrderDetail(int userId, int orderId) {
        return getOrderDetail(orderId, userId);
    }

    public OrderDetail payOrder(int userId, int orderId, int payMethod) {
        OrderAccess access = requireAccess(orderId, userId);
        if (access.status() != 1) {
            throw ApiException.conflict("当前订单状态不可支付");
        }
        Integer expired = jdbcClient.sql("""
                        SELECT CASE
                                   WHEN TIMESTAMPDIFF(SECOND, create_time, NOW()) >= :seconds THEN 1
                                   ELSE 0
                               END
                        FROM orders WHERE order_id = :orderId
                        """)
                .param("seconds", paymentTimeoutMinutes * 60L)
                .param("orderId", orderId)
                .query(Integer.class)
                .single();
        if (expired != null && expired == 1) {
            orderProcedureGateway.expireUnpaidOrder(orderId);
            throw ApiException.conflict("订单已超过支付时限，已自动关闭");
        }
        String message = orderProcedureGateway.payOrder(orderId, userId, payMethod);
        if (!message.startsWith("支付成功")) {
            throw ApiException.conflict(message);
        }
        return getOrderDetail(orderId, userId);
    }

    public OrderDetail cancelOrder(int userId, int orderId) {
        OrderAccess access = requireAccess(orderId, userId);
        if (access.status() != 1 && access.status() != 2) {
            throw ApiException.conflict("当前订单状态不允许取消或退款");
        }
        String message = orderProcedureGateway.cancelOrder(orderId, userId);
        if (!message.startsWith("订单已取消") && !message.startsWith("退款成功")) {
            throw ApiException.conflict(message);
        }
        return getOrderDetail(orderId, userId);
    }

    public OrderDetail confirmOrder(int userId, int orderId) {
        OrderAccess access = requireAccess(orderId, userId);
        if (access.status() != 3) {
            throw ApiException.conflict("只有已发货订单才能确认收货");
        }
        String message = orderProcedureGateway.confirmOrder(orderId, userId);
        if (!message.startsWith("交易完成")) {
            throw ApiException.conflict(message);
        }
        return getOrderDetail(orderId, userId);
    }

    public OrderDetail shipOrder(int orderId) {
        String message = orderProcedureGateway.shipOrder(orderId);
        if (!"发货成功".equals(message)) {
            throw ApiException.conflict(message);
        }
        return getOrderDetail(orderId, null);
    }

    @Transactional
    public int createReview(int userId, int orderId, CreateReviewRequest request) {
        OrderAccess access = requireAccess(orderId, userId);
        if (access.status() != 4) {
            throw ApiException.badRequest("只有已完成的订单才能评价");
        }
        Integer itemCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM order_item
                        WHERE order_id = :orderId AND sku_id = :skuId
                        """)
                .param("orderId", orderId)
                .param("skuId", request.skuId())
                .query(Integer.class)
                .single();
        if (itemCount == null || itemCount == 0) {
            throw ApiException.badRequest("该订单中没有购买过此商品");
        }
        Integer reviewCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM review
                        WHERE order_id = :orderId AND sku_id = :skuId
                        """)
                .param("orderId", orderId)
                .param("skuId", request.skuId())
                .query(Integer.class)
                .single();
        if (reviewCount != null && reviewCount > 0) {
            throw ApiException.conflict("该订单中的该商品已经评价过");
        }
        String content = request.content() == null || request.content().isBlank()
                ? null
                : request.content().trim();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO review (order_id, user_id, sku_id, rating, content)
                        VALUES (:orderId, :userId, :skuId, :rating, :content)
                        """)
                .param("orderId", orderId)
                .param("userId", userId)
                .param("skuId", request.skuId())
                .param("rating", request.rating())
                .param("content", content, java.sql.Types.VARCHAR)
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw ApiException.internal("评价保存后无法读取");
        }
        return key.intValue();
    }

    public PageResponse<AdminOrderSummary> adminList(
            Integer status, String orderNo, String username, int page, int size
    ) {
        validateStatusFilter(status);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Map<String, Object> params = new HashMap<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (status != null) {
            where.append(" AND o.status = :status");
            params.put("status", status);
        }
        if (orderNo != null && !orderNo.isBlank()) {
            where.append(" AND o.order_no LIKE CONCAT('%', :orderNo, '%')");
            params.put("orderNo", orderNo.trim());
        }
        if (username != null && !username.isBlank()) {
            where.append(" AND u.username LIKE CONCAT('%', :username, '%')");
            params.put("username", username.trim());
        }
        Integer total = jdbcClient.sql("""
                        SELECT COUNT(*) FROM orders o JOIN `user` u ON u.user_id = o.user_id
                        """ + where)
                .params(params)
                .query(Integer.class)
                .single();
        List<AdminOrderSummary> content = jdbcClient.sql("""
                        SELECT o.order_id, o.order_no, o.user_id, u.username, o.status,
                               o.pay_amount, o.create_time, o.pay_time, o.receiver_name
                        FROM orders o JOIN `user` u ON u.user_id = o.user_id
                        """ + where + " ORDER BY o.create_time DESC, o.order_id DESC LIMIT "
                        + ((safePage - 1) * safeSize) + ", " + safeSize)
                .params(params)
                .query((rs, rowNum) -> new AdminOrderSummary(
                        rs.getInt("order_id"),
                        rs.getString("order_no"),
                        rs.getInt("user_id"),
                        rs.getString("username"),
                        rs.getInt("status"),
                        statusText(rs.getInt("status")),
                        rs.getBigDecimal("pay_amount"),
                        rs.getObject("create_time", LocalDateTime.class),
                        rs.getObject("pay_time", LocalDateTime.class),
                        rs.getString("receiver_name")
                ))
                .list();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }

    public OrderDetail getAdminOrderDetail(int orderId) {
        return getOrderDetail(orderId, null);
    }

    public int expireTimedOutOrders() {
        List<Integer> orderIds = jdbcClient.sql("""
                        SELECT order_id FROM orders
                        WHERE status = 1
                          AND TIMESTAMPDIFF(SECOND, create_time, NOW()) >= :seconds
                        ORDER BY order_id ASC
                        LIMIT 200
                        """)
                .param("seconds", paymentTimeoutMinutes * 60L)
                .query(Integer.class)
                .list();
        int expired = 0;
        for (Integer orderId : orderIds) {
            try {
                String message = orderProcedureGateway.expireUnpaidOrder(orderId);
                if (message != null && message.startsWith("未支付订单已关闭")) {
                    expired++;
                }
            } catch (RuntimeException exception) {
                log.error("Failed to expire unpaid order {}", orderId, exception);
            }
        }
        return expired;
    }

    private OrderDetail getOrderDetail(int orderId, Integer requiredUserId) {
        OrderHeader header = jdbcClient.sql("""
                        SELECT o.order_id, o.order_no, o.user_id, u.username, o.uc_id, c.coupon_name,
                               o.receiver_name, o.receiver_phone, o.receiver_addr,
                               o.total_amount, o.discount, o.pay_amount, o.status,
                               o.create_time, o.pay_time, o.ship_time, o.complete_time,
                               o.cancel_time, o.refund_time
                        FROM orders o
                        JOIN `user` u ON u.user_id = o.user_id
                        LEFT JOIN user_coupon uc ON uc.uc_id = o.uc_id
                        LEFT JOIN coupon c ON c.coupon_id = uc.coupon_id
                        WHERE o.order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query(OrderService::mapOrderHeader)
                .optional()
                .orElseThrow(() -> ApiException.notFound("订单不存在"));
        if (requiredUserId != null && header.userId() != requiredUserId) {
            throw ApiException.notFound("订单不存在");
        }
        PaymentView payment = jdbcClient.sql("""
                        SELECT pay_id, pay_no, pay_method, amount, status, pay_time
                        FROM payment WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((rs, rowNum) -> new PaymentView(
                        rs.getInt("pay_id"),
                        rs.getString("pay_no"),
                        rs.getInt("pay_method"),
                        rs.getBigDecimal("amount"),
                        rs.getInt("status"),
                        rs.getObject("pay_time", LocalDateTime.class)
                ))
                .optional()
                .orElse(null);
        return new OrderDetail(
                header.orderId(),
                header.orderNo(),
                header.userId(),
                header.username(),
                header.receiverName(),
                header.receiverPhone(),
                header.receiverAddr(),
                header.ucId(),
                header.couponName(),
                header.totalAmount(),
                header.discount(),
                header.payAmount(),
                header.status(),
                statusText(header.status()),
                header.createTime(),
                header.payTime(),
                header.shipTime(),
                header.completeTime(),
                header.cancelTime(),
                header.refundTime(),
                findOrderItems(orderId),
                payment
        );
    }

    private List<OrderItemView> findOrderItems(int orderId) {
        return jdbcClient.sql("""
                        SELECT oi.item_id, oi.sku_id, oi.product_name, oi.spec, oi.price,
                               oi.quantity, oi.subtotal,
                               EXISTS (
                                   SELECT 1 FROM review r
                                   WHERE r.order_id = oi.order_id AND r.sku_id = oi.sku_id
                               ) AS reviewed,
                               (SELECT pi.image_url FROM product_image pi
                                JOIN sku s2 ON s2.product_id = pi.product_id
                                WHERE s2.sku_id = oi.sku_id
                                ORDER BY pi.is_primary DESC, pi.sort_order ASC, pi.image_id ASC
                                LIMIT 1) AS image_url
                        FROM order_item oi
                        WHERE oi.order_id = :orderId
                        ORDER BY oi.item_id ASC
                        """)
                .param("orderId", orderId)
                .query((rs, rowNum) -> new OrderItemView(
                        rs.getInt("item_id"),
                        rs.getInt("sku_id"),
                        rs.getString("product_name"),
                        rs.getString("spec"),
                        rs.getBigDecimal("price"),
                        rs.getInt("quantity"),
                        rs.getBigDecimal("subtotal"),
                        rs.getString("image_url"),
                        rs.getBoolean("reviewed")
                ))
                .list();
    }

    private OrderAccess requireAccess(int orderId, int userId) {
        OrderAccess access = jdbcClient.sql("""
                        SELECT user_id, status, create_time FROM orders WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((rs, rowNum) -> new OrderAccess(
                        rs.getInt("user_id"),
                        rs.getInt("status"),
                        rs.getObject("create_time", LocalDateTime.class)
                ))
                .optional()
                .orElseThrow(() -> ApiException.notFound("订单不存在"));
        if (access.userId() != userId) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权操作该订单");
        }
        return access;
    }

    private ApiException orderFailure(String message) {
        String text = message == null || message.isBlank() ? "下单失败" : message;
        HttpStatus status = text.contains("库存") || text.contains("并发")
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return new ApiException(status, "ORDER_FAILED", text);
    }

    private void validateStatusFilter(Integer status) {
        if (status != null && (status < 1 || status > 6)) {
            throw ApiException.badRequest("订单状态不正确");
        }
    }

    private static OrderHead mapOrderHead(ResultSet rs, int rowNum) throws SQLException {
        return new OrderHead(
                rs.getInt("order_id"),
                rs.getString("order_no"),
                rs.getInt("status"),
                rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("discount"),
                rs.getBigDecimal("pay_amount"),
                rs.getObject("create_time", LocalDateTime.class),
                rs.getObject("pay_time", LocalDateTime.class)
        );
    }

    private static OrderHeader mapOrderHeader(ResultSet rs, int rowNum) throws SQLException {
        int ucId = rs.getInt("uc_id");
        Integer nullableUcId = rs.wasNull() ? null : ucId;
        return new OrderHeader(
                rs.getInt("order_id"),
                rs.getString("order_no"),
                rs.getInt("user_id"),
                rs.getString("username"),
                rs.getString("receiver_name"),
                rs.getString("receiver_phone"),
                rs.getString("receiver_addr"),
                nullableUcId,
                rs.getString("coupon_name"),
                rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("discount"),
                rs.getBigDecimal("pay_amount"),
                rs.getInt("status"),
                rs.getObject("create_time", LocalDateTime.class),
                rs.getObject("pay_time", LocalDateTime.class),
                rs.getObject("ship_time", LocalDateTime.class),
                rs.getObject("complete_time", LocalDateTime.class),
                rs.getObject("cancel_time", LocalDateTime.class),
                rs.getObject("refund_time", LocalDateTime.class)
        );
    }

    public static String statusText(int status) {
        return switch (status) {
            case 1 -> "待支付";
            case 2 -> "已支付";
            case 3 -> "已发货";
            case 4 -> "已完成";
            case 5 -> "已取消";
            case 6 -> "已退款";
            default -> "未知";
        };
    }

    private record OrderAccess(int userId, int status, LocalDateTime createTime) {
    }

    private record OrderHead(
            int orderId,
            String orderNo,
            int status,
            BigDecimal totalAmount,
            BigDecimal discount,
            BigDecimal payAmount,
            LocalDateTime createTime,
            LocalDateTime payTime
    ) {
    }

    private record OrderHeader(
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
            LocalDateTime createTime,
            LocalDateTime payTime,
            LocalDateTime shipTime,
            LocalDateTime completeTime,
            LocalDateTime cancelTime,
            LocalDateTime refundTime
    ) {
    }
}
