package com.shopping.admin;

import com.shopping.admin.AdminContentDtos.AdminReviewView;
import com.shopping.admin.AdminContentDtos.StockLogView;
import com.shopping.common.api.PageResponse;
import com.shopping.common.exception.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AdminContentService {

    private final JdbcClient jdbcClient;

    public AdminContentService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public PageResponse<AdminReviewView> reviews(int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Integer total = jdbcClient.sql("SELECT COUNT(*) FROM review").query(Integer.class).single();
        List<AdminReviewView> content = jdbcClient.sql("""
                        SELECT r.review_id, o.order_no, u.username, p.product_name, s.spec,
                               r.rating, r.content, r.create_time
                        FROM review r
                        JOIN orders o ON o.order_id = r.order_id
                        JOIN `user` u ON u.user_id = r.user_id
                        JOIN order_item oi ON oi.order_id = r.order_id AND oi.sku_id = r.sku_id
                        JOIN sku s ON s.sku_id = r.sku_id
                        JOIN product p ON p.product_id = s.product_id
                        ORDER BY r.create_time DESC, r.review_id DESC
                        """ + " LIMIT " + ((safePage - 1) * safeSize) + ", " + safeSize)
                .query((rs, rowNum) -> new AdminReviewView(
                        rs.getInt("review_id"),
                        rs.getString("order_no"),
                        rs.getString("username"),
                        rs.getString("product_name"),
                        rs.getString("spec"),
                        rs.getInt("rating"),
                        rs.getString("content"),
                        rs.getObject("create_time", LocalDateTime.class)
                ))
                .list();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }

    public PageResponse<StockLogView> stockLogs(Integer changeType, int page, int size) {
        if (changeType != null && changeType != 1 && changeType != 2) {
            throw ApiException.badRequest("库存流水类型不正确");
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String where = changeType == null ? "" : " WHERE sl.change_type = :changeType";
        JdbcClient.StatementSpec countSpec =
                jdbcClient.sql("SELECT COUNT(*) FROM stock_log sl" + where);
        if (changeType != null) {
            countSpec = countSpec.param("changeType", changeType);
        }
        Integer total = countSpec.query(Integer.class).single();
        String dataSql = """
                SELECT sl.log_id, sl.sku_id, p.product_name, s.spec, sl.change_count,
                       sl.change_type, sl.order_id, o.order_no, sl.create_time
                FROM stock_log sl
                JOIN sku s ON s.sku_id = sl.sku_id
                JOIN product p ON p.product_id = s.product_id
                LEFT JOIN orders o ON o.order_id = sl.order_id
                """ + where + " ORDER BY sl.log_id DESC LIMIT " + ((safePage - 1) * safeSize) + ", " + safeSize;
        JdbcClient.StatementSpec dataSpec = jdbcClient.sql(dataSql);
        if (changeType != null) {
            dataSpec = dataSpec.param("changeType", changeType);
        }
        List<StockLogView> content = dataSpec
                .query((rs, rowNum) -> {
                    int nullableOrderId = rs.getInt("order_id");
                    Integer orderId = rs.wasNull() ? null : nullableOrderId;
                    return new StockLogView(
                            rs.getInt("log_id"),
                            rs.getInt("sku_id"),
                            rs.getString("product_name"),
                            rs.getString("spec"),
                            rs.getInt("change_count"),
                            rs.getInt("change_type"),
                            orderId,
                            rs.getString("order_no"),
                            rs.getObject("create_time", LocalDateTime.class)
                    );
                })
                .list();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }
}
