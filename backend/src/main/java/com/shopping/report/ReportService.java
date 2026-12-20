package com.shopping.report;

import com.shopping.common.exception.ApiException;
import com.shopping.report.ReportDtos.RepurchaseReport;
import com.shopping.report.ReportDtos.SalesPoint;
import com.shopping.report.ReportDtos.TopProduct;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReportService {

    private final JdbcClient jdbcClient;

    public ReportService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<TopProduct> topProducts(LocalDate startDate, LocalDate endDate, Integer limit) {
        DateRange range = resolveRange(startDate, endDate);
        int safeLimit = limit == null ? 10 : Math.min(Math.max(limit, 1), 50);
        return jdbcClient.sql("""
                        SELECT p.product_id, p.product_name,
                               SUM(oi.quantity) AS units_sold,
                               SUM(oi.subtotal) AS sales_amount
                        FROM order_item oi
                        JOIN sku s ON s.sku_id = oi.sku_id
                        JOIN product p ON p.product_id = s.product_id
                        JOIN orders o ON o.order_id = oi.order_id
                        WHERE o.status IN (2, 3, 4)
                          AND o.pay_time >= :startTime
                          AND o.pay_time < :endTime
                        GROUP BY p.product_id, p.product_name
                        ORDER BY units_sold DESC, sales_amount DESC, p.product_id ASC
                        LIMIT
                        """ + safeLimit)
                .param("startTime", range.startTime())
                .param("endTime", range.endTimeExclusive())
                .query((rs, rowNum) -> new TopProduct(
                        rs.getInt("product_id"),
                        rs.getString("product_name"),
                        rs.getLong("units_sold"),
                        rs.getBigDecimal("sales_amount")
                ))
                .list();
    }

    public RepurchaseReport repurchase(LocalDate startDate, LocalDate endDate) {
        DateRange range = resolveRange(startDate, endDate);
        RepurchaseReport report = jdbcClient.sql("""
                        SELECT COUNT(*) AS total_customers,
                               COALESCE(SUM(CASE WHEN cnt > 1 THEN 1 ELSE 0 END), 0) AS repeat_customers
                        FROM (
                            SELECT o.user_id, COUNT(*) AS cnt
                            FROM orders o
                            JOIN `user` u ON u.user_id = o.user_id
                            WHERE u.role = 0
                              AND o.status IN (2, 3, 4)
                              AND o.pay_time >= :startTime
                              AND o.pay_time < :endTime
                            GROUP BY o.user_id
                        ) customer_orders
                        """)
                .param("startTime", range.startTime())
                .param("endTime", range.endTimeExclusive())
                .query((rs, rowNum) -> {
                    long total = rs.getLong("total_customers");
                    long repeat = rs.getLong("repeat_customers");
                    BigDecimal rate = total == 0
                            ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                            : BigDecimal.valueOf(repeat)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
                    return new RepurchaseReport(total, repeat, rate);
                })
                .single();
        return report;
    }

    public List<SalesPoint> sales(LocalDate startDate, LocalDate endDate, String granularity) {
        DateRange range = resolveRange(startDate, endDate);
        String format;
        if (granularity == null || granularity.isBlank() || "day".equalsIgnoreCase(granularity)) {
            format = "%Y-%m-%d";
        } else if ("month".equalsIgnoreCase(granularity)) {
            format = "%Y-%m";
        } else {
            throw ApiException.badRequest("统计粒度只能是 day 或 month");
        }
        String sql = """
                SELECT period, amount,
                       SUM(amount) OVER (ORDER BY period) AS cumulative_amount
                FROM (
                    SELECT DATE_FORMAT(pay_time, '%s') AS period, SUM(amount) AS amount
                    FROM payment
                    WHERE status = 1
                      AND pay_time >= :startTime
                      AND pay_time < :endTime
                    GROUP BY DATE_FORMAT(pay_time, '%s')
                ) daily
                ORDER BY period ASC
                """.formatted(format, format);
        return jdbcClient.sql(sql)
                .param("startTime", range.startTime())
                .param("endTime", range.endTimeExclusive())
                .query((rs, rowNum) -> new SalesPoint(
                        rs.getString("period"),
                        rs.getBigDecimal("amount"),
                        rs.getBigDecimal("cumulative_amount")
                ))
                .list();
    }

    private DateRange resolveRange(LocalDate startDate, LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.minusDays(29) : startDate;
        if (start.isAfter(end)) {
            throw ApiException.badRequest("开始日期不能晚于结束日期");
        }
        return new DateRange(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    private record DateRange(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
    }
}
