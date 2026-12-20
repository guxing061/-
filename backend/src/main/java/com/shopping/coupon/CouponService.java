package com.shopping.coupon;

import com.shopping.common.api.PageResponse;
import com.shopping.common.exception.ApiException;
import com.shopping.coupon.CouponDtos.AdminCouponView;
import com.shopping.coupon.CouponDtos.ClaimResult;
import com.shopping.coupon.CouponDtos.CouponCreateRequest;
import com.shopping.coupon.CouponDtos.CouponUpdateRequest;
import com.shopping.coupon.CouponDtos.CouponView;
import com.shopping.coupon.CouponDtos.MyCouponView;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CouponService {

    private final JdbcClient jdbcClient;
    private final CouponProcedureGateway couponProcedureGateway;

    public CouponService(JdbcClient jdbcClient, CouponProcedureGateway couponProcedureGateway) {
        this.jdbcClient = jdbcClient;
        this.couponProcedureGateway = couponProcedureGateway;
    }

    public List<CouponView> availableForUser(int userId) {
        return jdbcClient.sql("""
                        SELECT c.coupon_id, c.coupon_name, c.threshold, c.amount, c.total_count,
                               c.remain_count, c.status, c.start_time, c.end_time,
                               EXISTS (
                                   SELECT 1 FROM user_coupon uc
                                   WHERE uc.user_id = :userId AND uc.coupon_id = c.coupon_id
                               ) AS claimed
                        FROM coupon c
                        WHERE c.status = 1
                          AND NOW() BETWEEN c.start_time AND c.end_time
                          AND (
                              c.remain_count > 0 OR EXISTS (
                                  SELECT 1 FROM user_coupon uc2
                                  WHERE uc2.user_id = :userId AND uc2.coupon_id = c.coupon_id
                              )
                          )
                        ORDER BY c.end_time ASC, c.coupon_id ASC
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> new CouponView(
                        rs.getInt("coupon_id"),
                        rs.getString("coupon_name"),
                        rs.getBigDecimal("threshold"),
                        rs.getBigDecimal("amount"),
                        rs.getInt("total_count"),
                        rs.getInt("remain_count"),
                        rs.getInt("status"),
                        rs.getObject("start_time", LocalDateTime.class),
                        rs.getObject("end_time", LocalDateTime.class),
                        rs.getBoolean("claimed")
                ))
                .list();
    }

    public List<MyCouponView> myCoupons(int userId) {
        return jdbcClient.sql("""
                        SELECT uc.uc_id, c.coupon_id, c.coupon_name, c.threshold, c.amount,
                               CASE
                                   WHEN uc.status = 1 THEN 1
                                   WHEN uc.status = 2 OR c.end_time < NOW() THEN 2
                                   ELSE 0
                               END AS effective_status,
                               c.start_time, c.end_time, uc.get_time
                        FROM user_coupon uc
                        JOIN coupon c ON c.coupon_id = uc.coupon_id
                        WHERE uc.user_id = :userId
                        ORDER BY effective_status ASC, c.end_time ASC, uc.uc_id ASC
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> new MyCouponView(
                        rs.getInt("uc_id"),
                        rs.getInt("coupon_id"),
                        rs.getString("coupon_name"),
                        rs.getBigDecimal("threshold"),
                        rs.getBigDecimal("amount"),
                        rs.getInt("effective_status"),
                        rs.getObject("start_time", LocalDateTime.class),
                        rs.getObject("end_time", LocalDateTime.class),
                        rs.getObject("get_time", LocalDateTime.class)
                ))
                .list();
    }

    public ClaimResult claim(int userId, int couponId) {
        ClaimResult result = couponProcedureGateway.claim(userId, couponId);
        if (!"领取成功".equals(result.message())) {
            String message = result.message() == null ? "领取失败" : result.message();
            if (message.contains("不存在")) {
                throw ApiException.notFound(message);
            }
            throw new ApiException(HttpStatus.CONFLICT, "CLAIM_FAILED", message);
        }
        return result;
    }

    public int expireUserCoupons() {
        return couponProcedureGateway.expireUserCoupons();
    }

    public PageResponse<AdminCouponView> adminList(String keyword, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String where = "";
        if (keyword != null && !keyword.isBlank()) {
            where = " WHERE c.coupon_name LIKE CONCAT('%', :keyword, '%')";
        }
        String countSql = "SELECT COUNT(*) FROM coupon c" + where;
        JdbcClient.StatementSpec countSpec = jdbcClient.sql(countSql);
        if (!where.isEmpty()) {
            countSpec = countSpec.param("keyword", keyword.trim());
        }
        Integer total = countSpec.query(Integer.class).single();
        String dataSql = """
                SELECT c.coupon_id, c.coupon_name, c.threshold, c.amount, c.total_count,
                       c.remain_count, c.status, c.start_time, c.end_time,
                       (SELECT COUNT(*) FROM user_coupon uc WHERE uc.coupon_id = c.coupon_id) AS claimed_count
                FROM coupon c
                """ + where + " ORDER BY c.coupon_id DESC LIMIT " + ((safePage - 1) * safeSize) + ", " + safeSize;
        JdbcClient.StatementSpec dataSpec = jdbcClient.sql(dataSql);
        if (!where.isEmpty()) {
            dataSpec = dataSpec.param("keyword", keyword.trim());
        }
        List<AdminCouponView> content = dataSpec
                .query((rs, rowNum) -> new AdminCouponView(
                        rs.getInt("coupon_id"),
                        rs.getString("coupon_name"),
                        rs.getBigDecimal("threshold"),
                        rs.getBigDecimal("amount"),
                        rs.getInt("total_count"),
                        rs.getInt("remain_count"),
                        rs.getInt("status"),
                        rs.getObject("start_time", LocalDateTime.class),
                        rs.getObject("end_time", LocalDateTime.class),
                        rs.getInt("claimed_count")
                ))
                .list();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }

    @Transactional
    public AdminCouponView create(CouponCreateRequest request) {
        validateCoupon(request.couponName(), request.threshold(), request.amount(),
                request.totalCount(), request.startTime(), request.endTime());
        int status = request.status() == null ? 1 : validateStatus(request.status());
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO coupon (coupon_name, threshold, amount, total_count, remain_count,
                                            status, start_time, end_time)
                        VALUES (:name, :threshold, :amount, :totalCount, :totalCount,
                                :status, :startTime, :endTime)
                        """)
                .param("name", request.couponName().trim())
                .param("threshold", request.threshold())
                .param("amount", request.amount())
                .param("totalCount", request.totalCount())
                .param("status", status)
                .param("startTime", request.startTime())
                .param("endTime", request.endTime())
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw ApiException.internal("创建优惠券后无法读取");
        }
        return findAdminCoupon(key.intValue());
    }

    @Transactional
    public AdminCouponView update(int couponId, CouponUpdateRequest request) {
        AdminCouponView current = lockAdminCoupon(couponId);
        validateCoupon(request.couponName(), request.threshold(), request.amount(),
                request.totalCount(), request.startTime(), request.endTime());
        int status = request.status() == null ? current.status() : validateStatus(request.status());

        if (current.claimedCount() > 0) {
            boolean coreChanged = request.threshold().compareTo(current.threshold()) != 0
                    || request.amount().compareTo(current.amount()) != 0
                    || !request.totalCount().equals(current.totalCount())
                    || !request.startTime().equals(current.startTime())
                    || !request.endTime().equals(current.endTime());
            if (coreChanged) {
                throw ApiException.conflict("已有用户领取，门槛、抵扣金额、发放总量和有效期不可修改");
            }
            jdbcClient.sql("""
                            UPDATE coupon SET coupon_name = :name, status = :status
                            WHERE coupon_id = :couponId
                            """)
                    .param("name", request.couponName().trim())
                    .param("status", status)
                    .param("couponId", couponId)
                    .update();
        } else {
            jdbcClient.sql("""
                            UPDATE coupon
                            SET coupon_name = :name, threshold = :threshold, amount = :amount,
                                total_count = :totalCount, remain_count = :totalCount,
                                status = :status, start_time = :startTime, end_time = :endTime
                            WHERE coupon_id = :couponId
                            """)
                    .param("name", request.couponName().trim())
                    .param("threshold", request.threshold())
                    .param("amount", request.amount())
                    .param("totalCount", request.totalCount())
                    .param("status", status)
                    .param("startTime", request.startTime())
                    .param("endTime", request.endTime())
                    .param("couponId", couponId)
                    .update();
        }
        return findAdminCoupon(couponId);
    }

    @Transactional
    public void delete(int couponId) {
        AdminCouponView current = lockAdminCoupon(couponId);
        if (current.claimedCount() > 0) {
            throw ApiException.conflict("已被领取的优惠券不能删除");
        }
        jdbcClient.sql("DELETE FROM coupon WHERE coupon_id = :couponId")
                .param("couponId", couponId)
                .update();
    }

    private AdminCouponView lockAdminCoupon(int couponId) {
        jdbcClient.sql("SELECT coupon_id FROM coupon WHERE coupon_id = :couponId FOR UPDATE")
                .param("couponId", couponId)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> ApiException.notFound("优惠券不存在"));
        return findAdminCoupon(couponId);
    }

    private AdminCouponView findAdminCoupon(int couponId) {
        return jdbcClient.sql("""
                        SELECT c.coupon_id, c.coupon_name, c.threshold, c.amount, c.total_count,
                               c.remain_count, c.status, c.start_time, c.end_time,
                               (SELECT COUNT(*) FROM user_coupon uc WHERE uc.coupon_id = c.coupon_id) AS claimed_count
                        FROM coupon c WHERE c.coupon_id = :couponId
                        """)
                .param("couponId", couponId)
                .query((rs, rowNum) -> new AdminCouponView(
                        rs.getInt("coupon_id"),
                        rs.getString("coupon_name"),
                        rs.getBigDecimal("threshold"),
                        rs.getBigDecimal("amount"),
                        rs.getInt("total_count"),
                        rs.getInt("remain_count"),
                        rs.getInt("status"),
                        rs.getObject("start_time", LocalDateTime.class),
                        rs.getObject("end_time", LocalDateTime.class),
                        rs.getInt("claimed_count")
                ))
                .optional()
                .orElseThrow(() -> ApiException.notFound("优惠券不存在"));
    }

    private void validateCoupon(
            String name, BigDecimal threshold, BigDecimal amount, Integer totalCount,
            LocalDateTime startTime, LocalDateTime endTime
    ) {
        if (name == null || name.isBlank()) {
            throw ApiException.badRequest("优惠券名称不能为空");
        }
        if (threshold == null || threshold.compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("使用门槛必须大于 0");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("抵扣金额必须大于 0");
        }
        if (amount.compareTo(threshold) > 0) {
            throw ApiException.badRequest("抵扣金额不能大于使用门槛");
        }
        if (totalCount == null || totalCount <= 0) {
            throw ApiException.badRequest("发放总量必须大于 0");
        }
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw ApiException.badRequest("失效时间必须晚于生效时间");
        }
    }

    private int validateStatus(int status) {
        if (status != 0 && status != 1) {
            throw ApiException.badRequest("领取状态不正确");
        }
        return status;
    }
}

